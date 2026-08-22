/**
 * Sync and update server for the Kick TV client.
 *
 * The shape of this thing is set by one property: it must be useless to
 * whoever runs it. It holds ciphertext it has no key for, it identifies a
 * household only by an Ed25519 public key it never issued, and it keeps no
 * log of who asked for what. See
 * `docs/decisions/0010-cihazlar-arasi-senkron.md`.
 *
 * That is also why it cannot merge: two TVs that disagree are reconciled on
 * the devices. All this can do is detect the disagreement, which is what
 * If-Match is for.
 */

/**
 * D1 hands BLOB columns over as arrays of numbers and expects them back the
 * same way; handing it a Uint8Array stores the string "104,101,108" instead.
 * Every blob crossing this boundary goes through Array.from / new Uint8Array
 * for that reason.
 */
export interface Env {
    DB: D1Database
    WRITE_LIMITER?: { limit(options: { key: string }): Promise<{ success: boolean }> }
    /** Fine-grained PAT, Contents: Read on the app repo. Never leaves this Worker. */
    GITHUB_TOKEN?: string
    /** owner/repo the releases are read from. */
    GITHUB_REPO?: string
}

/** Comfortably more than a household's favourites and positions. */
const MAX_BLOB_BYTES = 32 * 1024

/** A pairing package is one encrypted 32-byte secret and its nonce. */
const MAX_PACKAGE_BYTES = 4 * 1024

/** Long enough to read a code off one screen and walk to another. */
const PAIRING_TTL_MS = 5 * 60 * 1000

/** A space nobody has opened in half a year is not coming back. */
const SPACE_TTL_MS = 180 * 24 * 60 * 60 * 1000

/**
 * Leading zero bits required to create a space. Around a second on a slow TV
 * box, which nobody notices once; thousands of spaces stop being free.
 */
const POW_BITS = 20

export default {
    async fetch(request: Request, env: Env): Promise<Response> {
        const url = new URL(request.url)
        const path = url.pathname

        const space = path.match(/^\/v1\/space\/([A-Z2-7]{52})$/)
        if (space) {
            if (request.method === 'GET') return getSpace(request, env, space[1])
            if (request.method === 'PUT') return putSpace(request, env, space[1])
            return methodNotAllowed('GET, PUT')
        }

        if (path === '/v1/pair' && request.method === 'POST') return postPairing(request, env)

        if (path === '/v1/update/latest' && request.method === 'GET') return latestRelease(env)

        const download = path.match(/^\/v1\/update\/download\/([A-Za-z0-9._-]{1,64})$/)
        if (download && request.method === 'GET') return downloadRelease(env, download[1])

        const pairing = path.match(/^\/v1\/pair\/([0-9a-f]{64})$/)
        if (pairing && request.method === 'GET') return getPairing(env, pairing[1])

        return new Response('Not found', { status: 404 })
    },

    /**
     * The only thing that ever deletes anything on a schedule. Both sweeps
     * are of rows that have already stopped meaning anything.
     */
    async scheduled(_event: ScheduledController, env: Env): Promise<void> {
        const now = Date.now()
        await env.DB.batch([
            env.DB.prepare('DELETE FROM spaces WHERE updated_at < ?').bind(now - SPACE_TTL_MS),
            env.DB.prepare('DELETE FROM pairings WHERE expires_at < ?').bind(now),
        ])
    },
}

async function getSpace(request: Request, env: Env, syncId: string): Promise<Response> {
    const row = await env.DB.prepare('SELECT version, blob FROM spaces WHERE sync_id = ?')
        .bind(syncId)
        .first<{ version: number; blob: number[] }>()

    if (!row) return new Response('No such space', { status: 404 })

    const etag = `"${row.version}"`
    // A TV that opens twice in an evening should cost a read and nothing
    // else; the blob is small but the whole point is that most polls find
    // nothing new.
    if (request.headers.get('If-None-Match') === etag) {
        return new Response(null, { status: 304, headers: { ETag: etag } })
    }

    return new Response(new Uint8Array(row.blob), {
        status: 200,
        headers: {
            ETag: etag,
            'Content-Type': 'application/octet-stream',
            'Cache-Control': 'no-store',
        },
    })
}

async function putSpace(request: Request, env: Env, syncId: string): Promise<Response> {
    const publicKey = decodeBase32(syncId)
    if (!publicKey) return new Response('Malformed space id', { status: 400 })

    const ifMatch = request.headers.get('If-Match')
    if (!ifMatch) return new Response('If-Match required', { status: 428 })

    const signature = decodeBase64Url(request.headers.get('X-Signature') ?? '')
    if (!signature) return new Response('X-Signature required', { status: 401 })

    const body = new Uint8Array(await request.arrayBuffer())
    if (body.byteLength > MAX_BLOB_BYTES) {
        return new Response('Blob too large', { status: 413 })
    }

    if (!(await verifySignature(publicKey, signature, syncId, ifMatch, body))) {
        return new Response('Bad signature', { status: 401 })
    }

    if (!(await withinRateLimit(env, syncId))) {
        return new Response('Too many writes', { status: 429 })
    }

    const now = Date.now()
    const existing = await env.DB.prepare('SELECT version FROM spaces WHERE sync_id = ?')
        .bind(syncId)
        .first<{ version: number }>()

    if (!existing) {
        // Only creation is charged for. Once a space exists, its owner is
        // the only one who can write to it, so there is nothing left to
        // ration.
        if (ifMatch !== '*') return new Response('No such space', { status: 409 })
        if (!(await validProofOfWork(syncId, request.headers.get('X-Pow') ?? ''))) {
            return new Response(`Proof of work required (${POW_BITS} bits)`, { status: 403 })
        }

        // INSERT rather than upsert: two devices creating the same space at
        // once is not a thing that can happen honestly, and losing the race
        // should say 409 rather than silently overwrite.
        const created = await env.DB.prepare(
            'INSERT OR IGNORE INTO spaces (sync_id, version, blob, updated_at) VALUES (?, 1, ?, ?)',
        )
            .bind(syncId, Array.from(body), now)
            .run()

        if (!created.meta.changes) return new Response('Already exists', { status: 409 })
        return new Response(null, { status: 201, headers: { ETag: '"1"' } })
    }

    if (ifMatch !== `"${existing.version}"` && ifMatch !== String(existing.version)) {
        // The other TV got there first. The client pulls, merges, and
        // writes again — this server has no way to merge for it.
        return new Response('Version mismatch', {
            status: 409,
            headers: { ETag: `"${existing.version}"` },
        })
    }

    const next = existing.version + 1
    const updated = await env.DB.prepare(
        'UPDATE spaces SET version = ?, blob = ?, updated_at = ? WHERE sync_id = ? AND version = ?',
    )
        .bind(next, Array.from(body), now, syncId, existing.version)
        .run()

    // Lost the race between the read and the write; same answer as above.
    if (!updated.meta.changes) return new Response('Version mismatch', { status: 409 })

    return new Response(null, { status: 200, headers: { ETag: `"${next}"` } })
}

async function postPairing(request: Request, env: Env): Promise<Response> {
    let payload: { codeHash?: unknown; package?: unknown }
    try {
        payload = await request.json()
    } catch {
        return new Response('Malformed body', { status: 400 })
    }

    const codeHash = typeof payload.codeHash === 'string' ? payload.codeHash : ''
    if (!/^[0-9a-f]{64}$/.test(codeHash)) return new Response('Malformed code hash', { status: 400 })

    const encrypted = typeof payload.package === 'string' ? decodeBase64Url(payload.package) : null
    if (!encrypted) return new Response('Malformed package', { status: 400 })
    if (encrypted.byteLength > MAX_PACKAGE_BYTES) {
        return new Response('Package too large', { status: 413 })
    }

    if (!(await withinRateLimit(env, codeHash))) {
        return new Response('Too many pairings', { status: 429 })
    }

    // The code is generated on the TV and never sent here — only its hash
    // is, and the package is encrypted with a key derived from the code
    // itself. A code already in flight is refused rather than replaced, so
    // a second "add device" cannot quietly steal the first one's code.
    const stored = await env.DB.prepare(
        'INSERT OR IGNORE INTO pairings (code_hash, package, expires_at) VALUES (?, ?, ?)',
    )
        .bind(codeHash, Array.from(encrypted), Date.now() + PAIRING_TTL_MS)
        .run()

    if (!stored.meta.changes) return new Response('Code in use', { status: 409 })

    return new Response(JSON.stringify({ expiresInSeconds: PAIRING_TTL_MS / 1000 }), {
        status: 201,
        headers: { 'Content-Type': 'application/json' },
    })
}

async function getPairing(env: Env, codeHash: string): Promise<Response> {
    const now = Date.now()

    // Deleted as it is read, in one statement, so a code cannot be handed
    // out twice even if two requests arrive together. An expired row is
    // deleted too, and still answers 404.
    const row = await env.DB.prepare(
        'DELETE FROM pairings WHERE code_hash = ? RETURNING package, expires_at',
    )
        .bind(codeHash)
        .first<{ package: number[]; expires_at: number }>()

    if (!row || row.expires_at < now) return new Response('No such code', { status: 404 })

    return new Response(JSON.stringify({ package: encodeBase64Url(new Uint8Array(row.package)) }), {
        status: 200,
        headers: { 'Content-Type': 'application/json', 'Cache-Control': 'no-store' },
    })
}

/**
 * The newest release, as much of it as a TV needs to decide whether to
 * install it.
 *
 * The token that reads it lives here rather than in every installed APK,
 * which is the whole point: when it expires, one secret is replaced instead
 * of every television in the world being unable to update
 * (`docs/decisions/0011-guncelleme-worker-uzerinden.md`).
 *
 * Whether the version is newer is not decided here. The app parses and
 * compares tags already, and having two languages agree on what
 * `1.10.0 > 1.9.0` means is a bug waiting to happen.
 */
async function latestRelease(env: Env): Promise<Response> {
    const cacheKey = new Request('https://kick-tv-sync/internal/latest-release')
    const cached = await caches.default.match(cacheKey)
    if (cached) return cached

    const release = await gitHub(env, '/releases/latest')
    if (!release.ok) return new Response('No release', { status: release.status })

    const body = (await release.json()) as {
        tag_name?: string
        body?: string
        assets?: Array<{ name?: string; size?: number }>
    }
    const apk = (body.assets ?? []).find((asset) => asset.name?.toLowerCase().endsWith('.apk'))
    if (!apk) return new Response('Release has no APK', { status: 404 })

    const response = Response.json(
        {
            version: body.tag_name,
            notes: body.body ?? null,
            sizeBytes: apk.size ?? 0,
            downloadUrl: `/v1/update/download/${body.tag_name}`,
        },
        {
            // One shared token reading GitHub for every television there is
            // would meet the hourly limit quickly; five minutes of staleness
            // costs nobody anything.
            headers: { 'Cache-Control': 'public, max-age=300' },
        },
    )

    await caches.default.put(cacheKey, response.clone())
    return response
}

/**
 * Hands the TV straight to GitHub's own storage.
 *
 * The asset URL answers with a redirect to an address that needs no
 * credentials of its own, so the bytes never pass through here: no CPU, no
 * bandwidth, and nothing to get wrong about streaming twenty megabytes.
 */
async function downloadRelease(env: Env, tag: string): Promise<Response> {
    const release = await gitHub(env, `/releases/tags/${encodeURIComponent(tag)}`)
    if (!release.ok) return new Response('No such release', { status: 404 })

    const body = (await release.json()) as { assets?: Array<{ name?: string; url?: string }> }
    const apk = (body.assets ?? []).find((asset) => asset.name?.toLowerCase().endsWith('.apk'))
    if (!apk?.url) return new Response('Release has no APK', { status: 404 })

    const asset = await fetch(apk.url, {
        headers: gitHubHeaders(env, 'application/octet-stream'),
        redirect: 'manual',
    })

    const location = asset.headers.get('Location')
    if (asset.status >= 300 && asset.status < 400 && location) {
        return new Response(null, {
            status: 302,
            headers: { Location: location, 'Cache-Control': 'no-store' },
        })
    }

    // GitHub answered with the bytes instead of a redirect. Streaming them
    // is slower and costs this Worker something, but a television that
    // cannot update is worse.
    if (!asset.ok) return new Response('Asset unavailable', { status: 502 })
    return new Response(asset.body, {
        status: 200,
        headers: {
            'Content-Type': 'application/vnd.android.package-archive',
            'Cache-Control': 'no-store',
        },
    })
}

function gitHubHeaders(env: Env, accept: string): HeadersInit {
    const headers: Record<string, string> = {
        Accept: accept,
        // GitHub refuses requests without one.
        'User-Agent': 'kick-tv-sync',
    }
    if (env.GITHUB_TOKEN) headers.Authorization = `Bearer ${env.GITHUB_TOKEN}`
    return headers
}

function gitHub(env: Env, path: string): Promise<Response> {
    const repo = env.GITHUB_REPO ?? 'yunuskorkmaz/kick-tv'
    return fetch(`https://api.github.com/repos/${repo}${path}`, {
        headers: gitHubHeaders(env, 'application/vnd.github+json'),
    })
}

/**
 * What the device signs: the space it is writing to, the version it believes
 * it is replacing, and the bytes themselves.
 *
 * The version is in there so a captured write cannot be replayed once the
 * space has moved on, and the id is in there so a signature cannot be
 * lifted from one space onto another.
 */
async function verifySignature(
    publicKey: Uint8Array,
    signature: Uint8Array,
    syncId: string,
    ifMatch: string,
    body: Uint8Array,
): Promise<boolean> {
    const prefix = new TextEncoder().encode(`${syncId}\n${ifMatch}\n`)
    const message = new Uint8Array(prefix.byteLength + body.byteLength)
    message.set(prefix)
    message.set(body, prefix.byteLength)

    try {
        const key = await crypto.subtle.importKey('raw', publicKey, { name: 'Ed25519' }, false, [
            'verify',
        ])
        return await crypto.subtle.verify({ name: 'Ed25519' }, key, signature, message)
    } catch {
        return false
    }
}

async function validProofOfWork(syncId: string, nonce: string): Promise<boolean> {
    if (!nonce || nonce.length > 64) return false
    const digest = new Uint8Array(
        await crypto.subtle.digest('SHA-256', new TextEncoder().encode(`${syncId}:${nonce}`)),
    )

    let bits = POW_BITS
    for (const byte of digest) {
        if (bits >= 8) {
            if (byte !== 0) return false
            bits -= 8
            continue
        }
        return byte >> (8 - bits) === 0
    }
    return true
}

async function withinRateLimit(env: Env, key: string): Promise<boolean> {
    if (!env.WRITE_LIMITER) return true
    const { success } = await env.WRITE_LIMITER.limit({ key })
    return success
}

function methodNotAllowed(allow: string): Response {
    return new Response('Method not allowed', { status: 405, headers: { Allow: allow } })
}

const BASE32 = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567'

/** RFC 4648 base32, upper case, unpadded — 52 characters of it is a key. */
function decodeBase32(text: string): Uint8Array | null {
    const out = new Uint8Array(32)
    let buffer = 0
    let bits = 0
    let written = 0

    for (const char of text) {
        const value = BASE32.indexOf(char)
        if (value < 0) return null
        buffer = (buffer << 5) | value
        bits += 5
        if (bits >= 8) {
            bits -= 8
            if (written >= out.length) return null
            out[written++] = (buffer >> bits) & 0xff
        }
    }

    return written === out.length ? out : null
}

function decodeBase64Url(text: string): Uint8Array | null {
    if (!text || !/^[A-Za-z0-9_-]+$/.test(text)) return null
    const padded = text.replace(/-/g, '+').replace(/_/g, '/')
    try {
        const binary = atob(padded)
        const bytes = new Uint8Array(binary.length)
        for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i)
        return bytes
    } catch {
        return null
    }
}

function encodeBase64Url(bytes: Uint8Array): string {
    let binary = ''
    for (const byte of bytes) binary += String.fromCharCode(byte)
    return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
}
