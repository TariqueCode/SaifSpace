-- SaifSpace local database schema (SQLite via Room)
-- Local-only: no server, no user account. The virtualization engine owns
-- actual clone data directories; this registry is the UI truth and is
-- reconciled with engine state on every startup.

CREATE TABLE spaces (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    name          TEXT    NOT NULL,
    sort_order    INTEGER NOT NULL DEFAULT 0,
    lock_type     TEXT    NOT NULL DEFAULT 'none'
                  CHECK (lock_type IN ('none','pin','biometric')),
    pin_hash      TEXT,
    hidden        INTEGER NOT NULL DEFAULT 0 CHECK (hidden IN (0,1)),
    created_at    INTEGER NOT NULL,  -- epoch millis UTC
    updated_at    INTEGER NOT NULL
);

CREATE TABLE clones (
    id                        INTEGER PRIMARY KEY AUTOINCREMENT,
    space_id                  INTEGER NOT NULL
                              REFERENCES spaces(id) ON DELETE CASCADE,
    virtual_user_id           INTEGER NOT NULL,
    package_name              TEXT    NOT NULL,
    label                     TEXT    NOT NULL,
    version_name              TEXT,
    version_code              INTEGER,
    source                    TEXT    NOT NULL
                              CHECK (source IN ('installed_app','file_import')),
    signature_sha256          TEXT,
    signature_matches_system  INTEGER CHECK (signature_matches_system IN (0,1)),
    split_count               INTEGER NOT NULL DEFAULT 1,
    data_size_bytes           INTEGER NOT NULL DEFAULT 0,
    notifications_enabled     INTEGER NOT NULL DEFAULT 1
                              CHECK (notifications_enabled IN (0,1)),
    shortcut_created          INTEGER NOT NULL DEFAULT 0
                              CHECK (shortcut_created IN (0,1)),
    sort_order                INTEGER NOT NULL DEFAULT 0,
    status                    TEXT    NOT NULL DEFAULT 'ready'
                              CHECK (status IN ('ready','broken','updating')),
    created_at                INTEGER NOT NULL,
    last_launched_at          INTEGER,
    UNIQUE (space_id, package_name, virtual_user_id)
);
CREATE INDEX idx_clones_space_sort   ON clones(space_id, sort_order);
CREATE INDEX idx_clones_package      ON clones(package_name);
CREATE INDEX idx_clones_status       ON clones(status);

CREATE TABLE settings (
    id                        INTEGER PRIMARY KEY CHECK (id = 1),
    language                  TEXT    NOT NULL DEFAULT 'device'
                              CHECK (language IN ('device','bn','en')),
    theme                     TEXT    NOT NULL DEFAULT 'device'
                              CHECK (theme IN ('device','light','dark')),
    grid_columns              INTEGER NOT NULL DEFAULT 4,
    icon_size                 TEXT    NOT NULL DEFAULT 'medium'
                              CHECK (icon_size IN ('small','medium','large')),
    notification_master       INTEGER NOT NULL DEFAULT 1
                              CHECK (notification_master IN (0,1)),
    lock_type                 TEXT    NOT NULL DEFAULT 'none'
                              CHECK (lock_type IN ('none','pin','biometric')),
    pin_hash                  TEXT,
    battery_whitelist_ack     INTEGER NOT NULL DEFAULT 0
                              CHECK (battery_whitelist_ack IN (0,1)),
    update_check_enabled      INTEGER NOT NULL DEFAULT 1
                              CHECK (update_check_enabled IN (0,1))
);

CREATE TABLE import_jobs (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    file_name     TEXT    NOT NULL,
    format        TEXT    NOT NULL
                  CHECK (format IN ('apk','xapk','apkm','apks','zip')),
    package_name  TEXT,
    space_id      INTEGER REFERENCES spaces(id) ON DELETE SET NULL,
    state         TEXT    NOT NULL DEFAULT 'parsing'
                  CHECK (state IN ('parsing','installing','done','failed')),
    error         TEXT,
    created_at    INTEGER NOT NULL,
    finished_at   INTEGER
);
CREATE INDEX idx_import_jobs_state ON import_jobs(state, created_at);
