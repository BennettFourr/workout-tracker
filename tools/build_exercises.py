#!/usr/bin/env python3
"""Builds app/src/main/assets/exercises.json from tools/exercises.tsv.

Edit exercises.tsv (one exercise per line, tab separated), then run:

    python3 tools/build_exercises.py

Columns: id, name, primary muscle, secondary muscles (comma separated), equipment,
type, aliases (comma separated).

IDs are permanent: logged workouts and routines refer to them. Never change or
reuse an existing ID. The first 45 IDs (bench_press, squat, ...) come from
version 0.1.0 and must stay.
"""
import json
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "tools" / "exercises.tsv"
OUT = ROOT / "app" / "src" / "main" / "assets" / "exercises.json"

TYPES = {"weight_reps", "reps_only", "weighted_bodyweight", "assisted_bodyweight",
         "duration", "distance_duration", "weight_distance"}

# Extra search terms, by ID. Added to any aliases in the TSV.
EXTRA_ALIASES = {
    "overhead_press": ["OHP", "Military Press", "Shoulder Press"],
    "romanian_deadlift": ["RDL"],
    "romanian_deadlift_dumbbell": ["RDL", "DB RDL"],
    "skull_crusher": ["Lying Triceps Extension"],
    "butterfly_pec_deck": ["Pec Deck", "Pec Fly"],
    "deadlift_trap_bar": ["Hex Bar Deadlift", "Trap Bar Deadlift"],
    "farmers_walk": ["Farmer's Carry", "Farmer Carry"],
    "rowing_machine": ["Rowing", "Erg", "Rower"],
    "stair_machine": ["Stairmaster", "Stair Climber"],
    "cycling": ["Bike"],
    "spinning": ["Indoor Cycling", "Exercise Bike"],
    "air_bike": ["Assault Bike", "Fan Bike"],
    "treadmill": ["Running (Treadmill)"],
    "running": ["Jogging", "Run"],
    "tricep_pushdown": ["Cable Pushdown"],
    "triceps_rope_pushdown": ["Rope Pushdown"],
    "leg_curl": ["Hamstring Curl"],
    "seated_leg_curl_machine": ["Leg Curl", "Hamstring Curl"],
    "calf_raise": ["Calf Raise"],
    "hip_abduction_machine": ["Abductor Machine"],
    "hip_adduction_machine": ["Adductor Machine"],
    "plate_squeeze_svend_press": ["Svend Press"],
    "back_extension_hyperextension": ["Hyperextension"],
    "nordic_hamstrings_curls": ["Nordic Curl"],
    "dead_hang": ["Bar Hang"],
    "pull_up_assisted": ["Assisted Pull-up Machine"],
    "chin_up": ["Chin-up"],
    "pull_up": ["Pull-up"],
    "push_up": ["Push-up", "Press Up"],
    "dumbbell_row": ["One Arm Row", "Single Arm Row"],
}


def split(s):
    return [x.strip() for x in s.split(",") if x.strip()]


def main():
    exercises = []
    seen_ids, seen_names = set(), set()
    for n, line in enumerate(SRC.read_text(encoding="utf-8").splitlines(), 1):
        if not line.strip() or line.startswith("#"):
            continue
        cols = line.split("\t")
        cols += [""] * (7 - len(cols))
        id_, name, primary, secondary, equipment, type_, aliases = (c.strip() for c in cols[:7])
        problems = []
        if not id_ or id_ in seen_ids: problems.append(f"missing or duplicate id {id_!r}")
        if name.lower() in seen_names: problems.append(f"duplicate name {name!r}")
        if type_ not in TYPES: problems.append(f"unknown type {type_!r}")
        if not primary or not equipment: problems.append("missing muscle or equipment")
        if problems:
            sys.exit(f"{SRC.name}:{n}: " + "; ".join(problems))
        seen_ids.add(id_)
        seen_names.add(name.lower())
        alias_list = split(aliases)
        for a in EXTRA_ALIASES.get(id_, []):
            if a.lower() != name.lower() and a not in alias_list:
                alias_list.append(a)
        exercises.append({
            "id": id_, "name": name, "primary": primary, "secondary": split(secondary),
            "equipment": equipment, "type": type_, "aliases": alias_list,
        })
    unknown = set(EXTRA_ALIASES) - seen_ids
    if unknown:
        sys.exit(f"EXTRA_ALIASES has unknown ids: {sorted(unknown)}")
    exercises.sort(key=lambda e: e["name"].lower())
    OUT.parent.mkdir(parents=True, exist_ok=True)
    # One exercise per line keeps diffs readable.
    body = ",\n".join(json.dumps(e, ensure_ascii=False) for e in exercises)
    OUT.write_text('{"version": 1, "exercises": [\n' + body + "\n]}\n", encoding="utf-8")
    print(f"Wrote {len(exercises)} exercises to {OUT.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
