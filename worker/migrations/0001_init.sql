-- A space is the whole of one household's synced data: a version, and a
-- blob the server cannot read. There is no user table because there are no
-- users — sync_id is an Ed25519 public key and nothing else is known.
CREATE TABLE spaces (
    sync_id    TEXT    PRIMARY KEY,
    version    INTEGER NOT NULL,
    blob       BLOB    NOT NULL,
    updated_at INTEGER NOT NULL
);

-- For the nightly sweep of spaces nobody has touched in half a year.
CREATE INDEX idx_spaces_updated_at ON spaces (updated_at);

-- A pairing is a five-minute, single-use handover of the space secret from
-- one TV to another. The server stores it encrypted under a key derived
-- from the code the viewer carries between rooms, so this row is no more
-- readable than the blob is.
CREATE TABLE pairings (
    code_hash  TEXT    PRIMARY KEY,
    package    BLOB    NOT NULL,
    expires_at INTEGER NOT NULL
);

CREATE INDEX idx_pairings_expires_at ON pairings (expires_at);
