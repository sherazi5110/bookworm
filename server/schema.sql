-- The database behind worker.js (Cloudflare D1, bound as DB; a rate limit of 20 a minute is bound as GATE; it runs once a day to clear old notes)
CREATE TABLE IF NOT EXISTS notes (id INTEGER PRIMARY KEY, day TEXT NOT NULL, who TEXT NOT NULL, app TEXT, android INTEGER, device TEXT, notes TEXT NOT NULL);
CREATE INDEX IF NOT EXISTS notes_day ON notes (day, who);
CREATE INDEX IF NOT EXISTS notes_who ON notes (who);
-- one row for each note, easy to ask
CREATE VIEW IF NOT EXISTS each_note AS SELECT notes.id, day, who, app, android, device, json_extract(j.value, '$.k') AS kind, json_extract(j.value, '$.n') AS name, json_extract(j.value, '$.v') AS value, json_extract(j.value, '$.d') AS data FROM notes, json_each(notes.notes) AS j;
