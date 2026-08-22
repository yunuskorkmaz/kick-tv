/**
 * Walks every endpoint against a running Worker and checks what came back.
 *
 * Written in Node rather than as a shell script full of curl because two of
 * the things worth checking — that a good signature is accepted and a bad
 * one is not — need a key pair, and curl has no way to make one.
 *
 *   node tools/verify.mjs [baseUrl]     (default http://127.0.0.1:8787)
 */

const base = (process.argv[2] ?? 'http://127.0.0.1:8787').replace(/\/$/, '')
const BASE32 = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567'
const POW_BITS = 20

let failures = 0

function check(name, condition, detail = '') {
    const ok = Boolean(condition)
    if (!ok) failures++
    console.log(`${ok ? 'ok  ' : 'FAIL'}  ${name}${ok || !detail ? '' : ` — ${detail}`}`)
}

function base32(bytes) {
    let out = ''
    let buffer = 0
    let bits = 0
    for (const byte of bytes) {
        buffer = (buffer << 8) | byte
        bits += 8
        while (bits >= 5) {
            bits -= 5
            out += BASE32[(buffer >> bits) & 31]
        }
    }
    if (bits > 0) out += BASE32[(buffer << (5 - bits)) & 31]
    return out
}

function base64url(bytes) {
    return Buffer.from(bytes).toString('base64url')
}

async function sha256(text) {
    return new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text)))
}

function leadingZeroBits(digest) {
    let bits = 0
    for (const byte of digest) {
        if (byte === 0) {
            bits += 8
            continue
        }
        bits += Math.clz32(byte) - 24
        break
    }
    return bits
}

async function mine(syncId) {
    for (let nonce = 0; ; nonce++) {
        if (leadingZeroBits(await sha256(`${syncId}:${nonce}`)) >= POW_BITS) return String(nonce)
    }
}

/** Random per run, so the script can be run twice against the same server. */
function newCode() {
    const alphabet = '0123456789ABCDEFGHJKMNPQRSTVWXYZ'
    return Array.from(crypto.getRandomValues(new Uint8Array(8)))
        .map((b) => alphabet[b % alphabet.length])
        .join('')
}

async function newSpace() {
    const pair = await crypto.subtle.generateKey({ name: 'Ed25519' }, true, ['sign', 'verify'])
    const raw = new Uint8Array(await crypto.subtle.exportKey('raw', pair.publicKey))
    return { syncId: base32(raw), privateKey: pair.privateKey }
}

async function sign(privateKey, syncId, ifMatch, body) {
    const prefix = new TextEncoder().encode(`${syncId}\n${ifMatch}\n`)
    const message = new Uint8Array(prefix.byteLength + body.byteLength)
    message.set(prefix)
    message.set(body, prefix.byteLength)
    return base64url(new Uint8Array(await crypto.subtle.sign({ name: 'Ed25519' }, privateKey, message)))
}

async function put(space, ifMatch, body, extraHeaders = {}, signatureOverride) {
    return fetch(`${base}/v1/space/${space.syncId}`, {
        method: 'PUT',
        headers: {
            'If-Match': ifMatch,
            'X-Signature': signatureOverride ?? (await sign(space.privateKey, space.syncId, ifMatch, body)),
            ...extraHeaders,
        },
        body,
    })
}

const blob = (text) => new TextEncoder().encode(text)

const space = await newSpace()
const pow = await mine(space.syncId)

console.log(`base: ${base}`)
console.log(`space: ${space.syncId}\n`)

check('unknown space is 404', (await fetch(`${base}/v1/space/${space.syncId}`)).status === 404)

const noPow = await put(space, '*', blob('first'))
check('creating without proof of work is refused', noPow.status === 403, `got ${noPow.status}`)

const created = await put(space, '*', blob('first'), { 'X-Pow': pow })
check('creating with proof of work works', created.status === 201, `got ${created.status}`)
check('the new space is at version 1', created.headers.get('ETag') === '"1"')

const read = await fetch(`${base}/v1/space/${space.syncId}`)
check('the blob comes back unchanged', (await read.text()) === 'first')

const cached = await fetch(`${base}/v1/space/${space.syncId}`, { headers: { 'If-None-Match': '"1"' } })
check('an unchanged space answers 304', cached.status === 304, `got ${cached.status}`)

const forged = await put(space, '"1"', blob('forged'), {}, base64url(new Uint8Array(64)))
check('a bad signature is refused', forged.status === 401, `got ${forged.status}`)

const other = await newSpace()
const stolen = await put(
    space,
    '"1"',
    blob('stolen'),
    {},
    await sign(other.privateKey, space.syncId, '"1"', blob('stolen')),
)
check('another key cannot write to this space', stolen.status === 401, `got ${stolen.status}`)

const stale = await put(space, '"99"', blob('stale'))
check('a stale If-Match is a conflict', stale.status === 409, `got ${stale.status}`)

const updated = await put(space, '"1"', blob('second'))
check('a write at the current version is accepted', updated.status === 200, `got ${updated.status}`)
check('the version moved on', updated.headers.get('ETag') === '"2"')

const replayed = await put(space, '"1"', blob('first'))
check('the first write cannot be replayed', replayed.status === 409, `got ${replayed.status}`)

const huge = await put(space, '"2"', new Uint8Array(33 * 1024))
check('an oversized blob is refused', huge.status === 413, `got ${huge.status}`)

const unsigned = await fetch(`${base}/v1/space/${space.syncId}`, { method: 'PUT', body: 'x' })
check('an unsigned write is refused', unsigned.status === 428 || unsigned.status === 401)

check(
    'a malformed space id is not found',
    (await fetch(`${base}/v1/space/not-a-key`)).status === 404,
)

const code = newCode()
const codeHash = Buffer.from(await sha256(code)).toString('hex')
const pkg = base64url(blob('encrypted-secret'))

const paired = await fetch(`${base}/v1/pair`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ codeHash, package: pkg }),
})
check('a pairing package can be left', paired.status === 201, `got ${paired.status}`)

const reused = await fetch(`${base}/v1/pair`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ codeHash, package: pkg }),
})
check('a code in flight cannot be taken over', reused.status === 409, `got ${reused.status}`)

const collected = await fetch(`${base}/v1/pair/${codeHash}`)
check('the package comes back once', (await collected.json()).package === pkg)

const again = await fetch(`${base}/v1/pair/${codeHash}`)
check('and only once', again.status === 404, `got ${again.status}`)

// Run against a real deployment this leaves a space behind, and the sweep
// that would collect it is a hundred and eighty days away. Tidy up.
const swept = await put(space, `"${updated.headers.get('ETag')?.slice(1, -1) ?? 2}"`, new Uint8Array(0))
check('the space can be emptied afterwards', swept.status === 200 || swept.status === 409)
console.log('\nnote: the space row itself stays until the nightly sweep; delete it by hand')
console.log('      if you are running this against production often.')

console.log(`\n${failures === 0 ? 'all good' : `${failures} failed`}`)
process.exit(failures === 0 ? 0 : 1)
