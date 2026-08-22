# kick-tv-sync

The sync and update server for the Android TV client. One Worker, one D1
database, four endpoints.

It is built to be useless to whoever runs it: it stores ciphertext it has no
key for, identifies a household only by an Ed25519 public key it never
issued, and keeps no request log. The reasoning is in
[`docs/decisions/0010-cihazlar-arasi-senkron.md`](../docs/decisions/0010-cihazlar-arasi-senkron.md).

## Running it locally

```
npm install
npm run migrate:local
npm run dev
npm run verify              # walks every endpoint against localhost:8787
```

`verify` generates a key pair, mines the proof of work, and checks both what
should work and what should not — a forged signature, another key's
signature, a stale `If-Match`, an oversized blob, a pairing code collected
twice. It takes a base URL, so it works against a deployment too:

```
node tools/verify.mjs https://kick-tv-sync.<subdomain>.workers.dev
```

## Deploying

Deployed at **https://kick-tv-sync.codeoxy.workers.dev**, which is
what `DEFAULT_SERVER_URL` in the app points at. To stand up another one:

```
npx wrangler d1 create kick-tv-sync     # put the id in wrangler.toml
npm run migrate:remote
npm run deploy
node tools/verify.mjs https://<the address it prints>
```

Run `verify` against the deployment, not only against `wrangler dev`: the
first run immediately after a deploy can fail on routes that have not
propagated yet, and it is worth knowing that is what you are looking at.

## Endpoints

| | |
|---|---|
| `GET /v1/space/{syncId}` | 200 with the blob and an `ETag`, 304 on `If-None-Match`, 404 if unknown |
| `PUT /v1/space/{syncId}` | 201 on create, 200 on update, 409 on version mismatch, 401 unsigned, 403 without proof of work, 413 over 32 KB |
| `POST /v1/pair` | 201, `{codeHash, package}` — five minutes, single use, 409 if that code is in flight |
| `GET /v1/pair/{codeHash}` | 200 with the package and deletes it, 404 afterwards |

`syncId` is 52 characters of RFC 4648 base32: an Ed25519 public key. Every
`PUT` carries `X-Signature`, an Ed25519 signature over

```
{syncId}\n{If-Match}\n{body bytes}
```

The version is in the signed message so a captured write cannot be replayed
once the space has moved on, and the id is in it so a signature cannot be
lifted onto another space.

Creating a space also carries `X-Pow`: a nonce where
`SHA-256("{syncId}:{nonce}")` starts with 20 zero bits. About a second on a
slow TV box, once — and enough that filling the table with spaces is not
free. Writing to a space that already exists costs nothing extra; only its
owner can sign for it.

## Notes for whoever changes this

- **D1 hands BLOB columns back as arrays of numbers** and wants them back the
  same way. Binding a `Uint8Array` stores the string `"104,101,108"` instead,
  which round-trips through the API looking almost right.
- **The server cannot merge.** It has no key. `If-Match` exists so the client
  can be told to merge and try again.
- **Do not add request logging**, and do not turn on `observability` in
  `wrangler.toml`. That is a decision, not an oversight.
