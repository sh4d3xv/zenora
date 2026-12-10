#!/usr/bin/env python3
"""Validate ZENORA's Room migrations without an Android device.

It builds the v1 schema from Room's exported JSON, applies the SQL from
MIGRATION_1_2, MIGRATION_2_3 and MIGRATION_3_4 exactly as written in
ZenoraDatabase.kt, and compares the resulting tables, columns, indexes and
foreign keys with the exported v4 schema. Sample v1 rows are inserted first to
prove the additive migrations keep existing data and backfill provider ids.

Run from the repository root:  python3 tools/validate_room_migrations.py
"""
from __future__ import annotations

import json
import re
import sqlite3
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SCHEMA_DIR = ROOT / "app/schemas/com.zenora.music.data.local.ZenoraDatabase"
DB_SOURCE = ROOT / "app/src/main/java/com/zenora/music/data/local/ZenoraDatabase.kt"


def load_schema(version: int) -> dict:
    return json.loads((SCHEMA_DIR / f"{version}.json").read_text())["database"]


def apply_schema(conn: sqlite3.Connection, schema: dict) -> None:
    for entity in schema["entities"]:
        table = entity["tableName"]
        conn.execute(entity["createSql"].replace("${TABLE_NAME}", table))
        for index in entity.get("indices", []):
            conn.execute(index["createSql"].replace("${TABLE_NAME}", table))


def _balanced_arguments(block: str) -> list[str]:
    """Return every argument passed to db.execSQL(...), string literals intact."""
    results: list[str] = []
    cursor = 0
    needle = "db.execSQL("
    while True:
        start = block.find(needle, cursor)
        if start == -1:
            return results
        index = start + len(needle)
        depth = 1
        quote: str | None = None
        while index < len(block) and depth > 0:
            if quote:
                if block[index] == "\\":
                    index += 2
                    continue
                if block.startswith('"""', index):
                    if quote == '"""':
                        quote = None
                    index += 3
                    continue
                if block[index] == '"' and quote == '"':
                    quote = None
                index += 1
                continue
            if block.startswith('"""', index):
                quote = '"""'
                index += 3
                continue
            if block[index] == '"':
                quote = '"'
                index += 1
                continue
            if block[index] == "(":
                depth += 1
            elif block[index] == ")":
                depth -= 1
                if depth == 0:
                    break
            index += 1
        results.append(block[start + len(needle):index])
        cursor = index + 1


def kotlin_migration_sql(version_from: int) -> list[str]:
    """Extract the db.execSQL(...) arguments for one migration block."""
    text = DB_SOURCE.read_text()
    start = text.index(f"MIGRATION_{version_from}_{version_from + 1}")
    next_marker = f"MIGRATION_{version_from + 1}_{version_from + 2}"
    end = text.find(next_marker, start)
    block = text[start:end if end != -1 else len(text)]

    statements: list[str] = []
    for expression in _balanced_arguments(block):
        expression = expression.strip()
        if expression.startswith('"""'):
            body = expression[3:].split('"""', 1)[0]
            body = "\n".join(line.strip() for line in body.strip().splitlines())
            statements.append(body)
        else:
            parts = re.findall(r'"((?:[^"\\]|\\.)*)"', expression)
            body = "".join(parts).replace('\\"', '"').replace("\\\\", "\\")
            statements.append(body)
    if not statements:
        raise SystemExit(f"No SQL found for migration {version_from}")
    return statements


def fingerprint(conn: sqlite3.Connection) -> dict:
    tables = {}
    for (name,) in conn.execute(
        "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' "
        "AND name NOT LIKE 'android_%' ORDER BY name"
    ):
        columns = [
            (row[1], row[2], row[3], row[4], row[5])
            for row in conn.execute(f"PRAGMA table_info(`{name}`)")
        ]
        indexes = sorted(
            row[0]
            for row in conn.execute(
                "SELECT name FROM sqlite_master WHERE type='index' AND tbl_name=? "
                "AND name NOT LIKE 'sqlite_%'",
                (name,),
            )
        )
        foreign_keys = [
            (row[2], row[3], row[4], row[5], row[6])
            for row in conn.execute(f"PRAGMA foreign_key_list(`{name}`)")
        ]
        tables[name] = (columns, indexes, foreign_keys)
    return tables


def main() -> int:
    v1 = load_schema(1)
    target_version = 4
    target = load_schema(target_version)

    actual = sqlite3.connect(":memory:")
    apply_schema(actual, v1)

    # Rows that must survive the migrations.
    actual.execute(
        "INSERT INTO tracks (id,title,artist,album,durationMs,uri,artworkUri,source,"
        "externalUrl,playable,dateAdded,trackNumber,genre) VALUES "
        "('youtube:abc','Song','Artist','Album',1234,NULL,NULL,'YOUTUBE',"
        "'https://music.youtube.com/watch?v=abc',1,100,0,NULL)"
    )
    actual.execute("INSERT INTO favorites (trackId, addedAt) VALUES ('youtube:abc', 200)")
    actual.execute("INSERT INTO history (trackId, playedAt) VALUES ('youtube:abc', 300)")
    actual.execute(
        "INSERT INTO playlists (id,name,description,coverUri,createdAt,updatedAt,source,"
        "remoteId,isImported) VALUES (1,'Mix',NULL,NULL,400,400,'YOUTUBE','MPLYt123',1)"
    )
    actual.execute(
        "INSERT INTO playlist_tracks (playlistId,trackId,position,addedAt) "
        "VALUES (1,'youtube:abc',0,500)"
    )
    for statement in kotlin_migration_sql(1):
        actual.execute(statement)

    # lyrics_cache only exists from v2 on; this row proves 2 -> 3 keeps the
    # manual offset while adding the structured columns.
    actual.execute(
        "INSERT INTO lyrics_cache (trackKey,provider,syncedLyrics,plainLyrics,instrumental,"
        "sourceLabel,offsetMs,fetchedAt) VALUES ('youtube:abc','LRCLIB','[0] hi','hi',0,"
        "'LRCLIB',250,600)"
    )

    for statement in kotlin_migration_sql(2):
        actual.execute(statement)

    # 3 -> 4 adds only the offline cache; it must leave every existing row
    # untouched and start empty.
    for statement in kotlin_migration_sql(3):
        actual.execute(statement)
    actual.execute(f"PRAGMA user_version = {target_version}")

    expected = sqlite3.connect(":memory:")
    apply_schema(expected, target)

    actual_schema = fingerprint(actual)
    expected_schema = fingerprint(expected)
    problems: list[str] = []

    for table in sorted(set(expected_schema) | set(actual_schema)):
        if table not in actual_schema:
            problems.append(f"missing table {table}")
            continue
        if table not in expected_schema:
            problems.append(f"unexpected table {table}")
            continue
        actual_columns, actual_indexes, actual_fks = actual_schema[table]
        expected_columns, expected_indexes, expected_fks = expected_schema[table]
        if actual_columns != expected_columns:
            problems.append(
                f"{table}: columns differ\n  actual  ={actual_columns}\n"
                f"  expected={expected_columns}"
            )
        if actual_indexes != expected_indexes:
            problems.append(
                f"{table}: indexes differ {actual_indexes} != {expected_indexes}"
            )
        if sorted(actual_fks) != sorted(expected_fks):
            problems.append(
                f"{table}: foreign keys differ {actual_fks} != {expected_fks}"
            )

    checks = [
        (
            "track row preserved",
            actual.execute(
                "SELECT title FROM tracks WHERE id='youtube:abc'"
            ).fetchone()
            == ("Song",),
        ),
        (
            "youtube provider backfilled",
            actual.execute(
                "SELECT providerType, providerId FROM tracks WHERE id='youtube:abc'"
            ).fetchone()
            == ("YOUTUBE", "abc"),
        ),
        (
            "favorite preserved",
            actual.execute("SELECT COUNT(*) FROM favorites").fetchone()[0] == 1,
        ),
        (
            "history preserved",
            actual.execute("SELECT COUNT(*) FROM history").fetchone()[0] == 1,
        ),
        (
            "playlist membership preserved",
            actual.execute("SELECT COUNT(*) FROM playlist_tracks").fetchone()[0] == 1,
        ),
        (
            "lyrics offset preserved",
            actual.execute(
                "SELECT offsetMs FROM lyrics_cache WHERE trackKey='youtube:abc'"
            ).fetchone()
            == (250,),
        ),
        (
            "new lyrics columns default safely",
            actual.execute(
                "SELECT wordsJson, expiresAt, format FROM lyrics_cache "
                "WHERE trackKey='youtube:abc'"
            ).fetchone()
            == (None, 0, None),
        ),
        (
            "playback_state is empty",
            actual.execute("SELECT COUNT(*) FROM playback_state").fetchone()[0] == 0,
        ),
        (
            "downloads is empty",
            actual.execute("SELECT COUNT(*) FROM downloads").fetchone()[0] == 0,
        ),
    ]
    for label, ok in checks:
        if not ok:
            problems.append(f"data check failed: {label}")

    if problems:
        print(f"FAIL: Room migrations do not match the exported v{target_version} schema")
        for problem in problems:
            print(" -", problem)
        return 1

    print(f"PASS: v1 -> v2 -> v3 -> v{target_version} matches the exported "
          f"v{target_version} schema")
    for label, _ in checks:
        print("  ok:", label)
    return 0


if __name__ == "__main__":
    sys.exit(main())
