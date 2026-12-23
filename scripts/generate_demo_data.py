#!/usr/bin/env python3
"""
Generates backend/src/main/resources/db/demo/demo-data.sql: demo users and ~250 reports
with reviews, assignments, status changes, comments and timeline events.

All times are written relative to NOW() when the script runs, so the dashboard always
shows recent data. The output is deterministic (fixed random seed).

    python scripts/generate_demo_data.py
"""
import random
from pathlib import Path

import bcrypt

random.seed(2026)

DEMO_PASSWORD = "Demo!2026"   # dev-only, same for every demo account (see README)
HASH = bcrypt.hashpw(DEMO_PASSWORD.encode(), b"$2b$10$demoDataSaltForDevOnle").decode().replace("$2b$", "$2a$", 1)
DAYS = 90
REPORTS = 250

# ---------------------------------------------------------------- people
ADMINS = [("dana.whitfield", "Dana Whitfield")]
SUPERVISORS = [
    ("sup.martinez", "Elena Martinez"),
    ("sup.okafor", "Chidi Okafor"),
    ("sup.lindqvist", "Erik Lindqvist"),
]
OFFICERS = [  # username, name, supervisor, active, must_change_password
    ("j.alvarez", "Jorge Alvarez", "sup.martinez", True, False),
    ("p.nguyen", "Phuong Nguyen", "sup.martinez", True, False),
    ("m.brooks", "Marcus Brooks", "sup.martinez", True, False),
    ("s.kowalski", "Sara Kowalski", "sup.martinez", True, False),
    ("a.haddad", "Amira Haddad", "sup.okafor", True, False),
    ("t.reilly", "Tom Reilly", "sup.okafor", True, False),
    ("k.tanaka", "Kenji Tanaka", "sup.okafor", True, False),
    ("l.dubois", "Lucie Dubois", "sup.okafor", False, False),      # disabled account
    ("r.patel", "Rohan Patel", "sup.lindqvist", True, False),
    ("g.osei", "Grace Osei", "sup.lindqvist", True, False),
    ("b.fischer", "Ben Fischer", "sup.lindqvist", True, False),
    ("n.romero", "Nadia Romero", "sup.lindqvist", True, True),     # new hire: must change password
    ("c.walsh", "Connor Walsh", None, True, False),                # not assigned to a supervisor yet
]
NAMES = {u: n for u, n in ADMINS + SUPERVISORS}
NAMES.update({o[0]: o[1] for o in OFFICERS})
NAMES["admin"] = None  # looked up from the database
SUPERVISOR_OF = {o[0]: o[2] for o in OFFICERS}
TEAM = {s: [o[0] for o in OFFICERS if o[2] == s and o[3]] for s, _ in SUPERVISORS}
ADMIN_USERS = ["admin", "dana.whitfield"]
# Officers who can file reports (active, with a supervisor). Lucie filed reports before she was disabled.
REPORTERS = [o[0] for o in OFFICERS if o[2] and o[0] != "n.romero"]

# ---------------------------------------------------------------- reference data (names from V4)
LOCATIONS = {
    "Main Entrance": 14, "Lobby": 12, "Office Floor 2": 8, "Parking Garage": 22,
    "Loading Dock": 16, "Warehouse": 15, "Perimeter Fence": 13,
}
TYPE_WEIGHTS = {
    "Theft": 14, "Trespassing": 13, "Vandalism": 10, "Suspicious Activity": 20,
    "Medical Emergency": 6, "Fire / Alarm": 9, "Safety Hazard": 18, "Other": 10,
}
LIKELY_PLACES = {
    "Theft": ["Parking Garage", "Loading Dock", "Warehouse", "Lobby"],
    "Trespassing": ["Perimeter Fence", "Loading Dock", "Parking Garage", "Warehouse"],
    "Vandalism": ["Parking Garage", "Perimeter Fence", "Main Entrance"],
    "Medical Emergency": ["Lobby", "Office Floor 2", "Warehouse", "Main Entrance"],
    "Fire / Alarm": ["Warehouse", "Office Floor 2", "Loading Dock", "Lobby"],
    "Safety Hazard": ["Warehouse", "Loading Dock", "Office Floor 2", "Parking Garage", "Lobby"],
}
SEVERITY_BY_TYPE = {  # LOW, MEDIUM, HIGH, CRITICAL weights
    "Theft": [2, 5, 3, 1], "Trespassing": [3, 5, 2, 1], "Vandalism": [4, 5, 1, 0],
    "Suspicious Activity": [6, 4, 1, 0], "Medical Emergency": [1, 3, 4, 2],
    "Fire / Alarm": [3, 3, 2, 1], "Safety Hazard": [4, 5, 2, 0], "Other": [7, 3, 0, 0],
}

TEMPLATES = {
    "Theft": [
        ("Catalytic converter stolen from {car}", "Owner of a {car} reported the catalytic converter missing when starting the vehicle. Cut marks visible on the exhaust. Area checked; no suspects present."),
        ("Package missing from {place}", "A delivery logged at {time_word} could not be located during the follow-up check. Courier tracking shows it was signed for. Reviewing footage from the nearest camera."),
        ("Laptop reported stolen", "Employee reported a company laptop missing from their desk after a short break. Asset tag noted. Badge access logs requested for the floor."),
        ("Bicycle taken from rack", "Cable lock found cut at the bike rack. Owner provided description of the bike (blue road bike). No camera coverage of that rack."),
        ("Pallet of stock unaccounted for", "Inventory count found one pallet short against the manifest. Possible mis-scan rather than theft; checking with the receiving team."),
        ("Wallet stolen from break room", "Staff member left a wallet on the table for roughly ten minutes. Cards have been cancelled by the owner."),
    ],
    "Trespassing": [
        ("Unauthorized person at {place}", "Individual without a badge found at {place} during patrol. Asked to leave and escorted off site without incident. Description logged."),
        ("Fence line breach detected", "Gap found in the perimeter fence near the north corner. Footprints leading toward the warehouse. Area swept; nobody found. Temporary barrier placed."),
        ("Tailgating through staff entrance", "Visitor followed an employee through the badge door without scanning. Stopped at the second door and redirected to reception."),
        ("Person sleeping in stairwell", "Individual found sleeping in the garage stairwell. Woke and left when asked. Offered information about local shelters."),
        ("After-hours entry to loading area", "Motion sensor triggered after hours. Two people seen leaving over the fence when the officer arrived."),
    ],
    "Vandalism": [
        ("Graffiti on {place} wall", "Fresh spray paint tags found on the wall at {place}. Photos taken. Facilities notified for removal."),
        ("Vehicle windows smashed", "Rear window broken on a {car}; nothing appears to have been taken. Owner notified and police report number obtained."),
        ("Damaged badge reader", "Card reader at {place} found cracked with the cover pried off. Door secured manually until repaired."),
        ("Tyres slashed in garage", "Two tyres slashed on a {car} on level P1. Reviewing camera footage for the time window."),
    ],
    "Suspicious Activity": [
        ("Person photographing {place}", "Individual seen taking photos of entry points at {place} for several minutes. Left on foot when approached. Description passed to the next shift."),
        ("Unattended bag in {place}", "Backpack left unattended for over 20 minutes. Owner located after a page and the bag was returned. No further action."),
        ("Vehicle idling near perimeter", "Dark sedan parked by the fence with the engine running for 30+ minutes. Plate recorded. Vehicle left when patrol approached."),
        ("Door found propped open", "Fire exit at {place} propped open with a wedge. Door closed and alarm reset. Checked nearby areas; nothing out of place."),
        ("Repeated badge failures", "Same badge failed at three doors within five minutes. Holder identified; badge was expired. Sent to reception for renewal."),
        ("Drone flying over site", "Small drone observed hovering over the warehouse roof for about five minutes before flying east."),
    ],
    "Medical Emergency": [
        ("Employee fainted in {place}", "Staff member collapsed briefly at {place}. First aid given and EMS called as a precaution. Employee was alert and declined transport."),
        ("Slip and fall injury", "Visitor slipped near the entrance and injured their wrist. First aid applied; visitor drove themselves to urgent care. Area checked for hazards."),
        ("Cut hand on packaging", "Warehouse worker cut their hand on strapping. Wound cleaned and dressed. Incident form completed with the supervisor."),
        ("Allergic reaction in cafeteria", "Employee had a mild allergic reaction after lunch. Used their own auto-injector; EMS attended and transported as a precaution."),
    ],
    "Fire / Alarm": [
        ("Fire alarm activation at {place}", "Alarm triggered at {place}. Building evacuated per procedure. Cause found to be {cause}. All clear given and alarm reset."),
        ("Smoke reported from bin", "Smoke from an outdoor waste bin near the loading dock. Extinguished with a water extinguisher. Likely a discarded cigarette."),
        ("Sprinkler head damaged", "Forklift struck a sprinkler head in the warehouse causing a small water discharge. Valve shut off and maintenance called."),
        ("Burning smell on floor 2", "Staff reported a burning smell near the print room. Source traced to an overheating power strip, which was unplugged."),
    ],
    "Safety Hazard": [
        ("Spill in {place}", "Liquid spill across the walkway at {place}. Area coned off and cleaning requested. Cleared within 30 minutes."),
        ("Broken light in parking garage", "Several lights out on level P1 leaving a dark section near the stairwell. Maintenance ticket raised."),
        ("Blocked fire exit", "Pallets stacked in front of a fire exit in the warehouse. Shift lead asked to clear it immediately; cleared on re-check."),
        ("Loose handrail on stairs", "Handrail on the east stairwell is loose at the second landing. Taped off and reported to facilities."),
        ("Icy walkway at entrance", "Ice on the main walkway after overnight freeze. Grit applied and warning signs placed."),
        ("Exposed wiring in ceiling tile", "Ceiling tile displaced in the corridor showing exposed wiring. Area cordoned off pending electrician."),
    ],
    "Other": [
        ("Lost property handed in", "{item} handed in at reception. Logged and stored in the lost property cabinet."),
        ("Noise complaint from neighbour", "Neighbouring business complained about reversing alarms at night. Passed to the logistics manager."),
        ("Visitor escort requested", "Contractor arrived without an escort booked. Escort arranged and contractor signed in."),
        ("Lift stuck between floors", "Lift stopped between floors 1 and 2 with one passenger. Lift company called; passenger released after 25 minutes, unharmed."),
    ],
}
CARS = ["silver Toyota Prius", "white Ford Transit", "black Honda Civic", "grey VW Golf", "red Mazda CX-5", "blue Tesla Model 3"]
CAUSES = ["burnt toast in the kitchenette", "dust from contractor work", "a faulty detector", "steam from the shower block", "an accidental call-point activation"]
ITEMS = ["A set of car keys", "A black umbrella", "A phone charger", "A reading glasses case", "A hi-vis jacket"]
TIME_WORDS = ["early morning", "mid-afternoon", "late evening", "the start of the shift"]

RESOLUTIONS = [
    "Footage reviewed and the matter passed to local police with the report number on file.",
    "Facilities completed the repair and the area was re-checked by patrol.",
    "Owner contacted and the item returned. No further action needed.",
    "Area made safe and the hazard removed. Added to the weekly inspection checklist.",
    "Individual identified and given a formal warning by site management.",
    "Root cause fixed by maintenance; no repeat in the following week.",
    "Insurance claim raised by the owner; our part is complete.",
    "Patrol frequency increased for this area for the next two weeks.",
    "Reviewed with the team at the shift briefing. Procedure reminder sent to all staff.",
]
COMMENTS_BY_ROLE = {
    "officer": [
        "Added the camera reference to the description.",
        "Spoke to the witness again; their account matches.",
        "Checked the area on my next round, all quiet.",
        "Photos uploaded to the shared drive under today's date.",
        "Facilities said they will be out tomorrow morning.",
    ],
    "supervisor": [
        "Thanks, good detail. Please attach the footage timestamps.",
        "Can you confirm whether anyone else witnessed this?",
        "Flagging this for the morning handover.",
        "Second report in this area this month. Let's keep an eye on it.",
        "Assigned for follow-up. Update here once done.",
    ],
    "admin": [
        "Reviewed. Please make sure the police reference is recorded.",
        "Escalated to the facilities manager.",
        "Linking this with the earlier report from the same location.",
        "Good handling. No further action from my side.",
    ],
}

# ---------------------------------------------------------------- helpers
def q(s):
    # No ';' inside values, so any SQL runner can split statements on ';'
    return "'" + s.replace(";", ",").replace("\\", "\\\\").replace("'", "''") + "'"

def role_of(u):
    if u in ADMIN_USERS:
        return "admin"
    if u in NAMES and u in dict(SUPERVISORS):
        return "supervisor"
    return "officer"

def pick(weights: dict):
    return random.choices(list(weights), weights=list(weights.values()))[0]

def var(u):
    return "@u_" + u.replace(".", "_")

def display_name(u):
    return NAMES[u] if NAMES[u] else None

HOUR_WEIGHTS = [5, 5, 6, 5, 4, 3, 3, 4, 6, 7, 7, 7, 8, 7, 7, 7, 8, 9, 10, 10, 10, 9, 8, 6]

out = []
w = out.append
w("-- Demo data for local development. GENERATED by scripts/generate_demo_data.py - edit that, not this.")
w(f"-- Every demo account uses the password documented in the README. {REPORTS} reports over the last {DAYS} days.")
w("-- Loaded once by DemoDataSeeder (skipped if the demo accounts already exist).")
w("")
w("SET @admin = COALESCE((SELECT id FROM users WHERE username = 'admin'), (SELECT MIN(id) FROM users WHERE role = 'ADMIN'));")
w("SET @admin_name = (SELECT full_name FROM users WHERE id = @admin);")
LOC_VAR = {n: f"@loc_{k}" for k, n in enumerate(LOCATIONS)}
TYPE_VAR = {n: f"@type_{k}" for k, n in enumerate(TYPE_WEIGHTS)}
for name, v in LOC_VAR.items():
    w(f"SET {v} = COALESCE((SELECT id FROM locations WHERE name = {q(name)}), (SELECT MIN(id) FROM locations));")
for name, v in TYPE_VAR.items():
    w(f"SET {v} = COALESCE((SELECT id FROM incident_types WHERE name = {q(name)}), (SELECT MIN(id) FROM incident_types));")
w("")

# users
def user_insert(u, n, role, sup=None, active=True, mcp=False, created_days=120):
    email = f"{u}@incidents.local"
    w(
        "INSERT INTO users (username, email, password_hash, full_name, role, active, must_change_password, supervisor_id, created_at) "
        f"VALUES ({q(u)}, {q(email)}, {q(HASH)}, {q(n)}, '{role}', {str(active).upper()}, {str(mcp).upper()}, "
        f"{var(sup) if sup else 'NULL'}, NOW() - INTERVAL {created_days} DAY);"
    )
    w(f"SET {var(u)} = LAST_INSERT_ID();")

w(f"SET {var('admin')} = @admin;")
for u, n in ADMINS:
    user_insert(u, n, "ADMIN", created_days=200)
for u, n in SUPERVISORS:
    user_insert(u, n, "SUPERVISOR", created_days=180)
for u, n, sup, active, mcp in OFFICERS:
    user_insert(u, n, "OFFICER", sup, active, mcp, created_days=2 if mcp else random.randint(95, 170))
w("")


def name_expr(u):
    return "@admin_name" if u == "admin" else q(NAMES[u])

# ---------------------------------------------------------------- reports
# Ages skew recent: more reports in the last few weeks
ages = sorted((min(DAYS - 1, int(random.expovariate(1 / 32))) for _ in range(REPORTS)), reverse=True)
counts = {"statuses": {}, "assigned": 0, "comments": 0, "events": 0}

for i, age in enumerate(ages):
    itype = pick(TYPE_WEIGHTS)
    places = LIKELY_PLACES.get(itype)
    loc = random.choice(places) if places and random.random() < 0.75 else pick(LOCATIONS)
    sev = random.choices(["LOW", "MEDIUM", "HIGH", "CRITICAL"], weights=SEVERITY_BY_TYPE[itype])[0]
    title, desc = random.choice(TEMPLATES[itype])
    fill = dict(place=loc, car=random.choice(CARS), cause=random.choice(CAUSES), item=random.choice(ITEMS), time_word=random.choice(TIME_WORDS))
    title, desc = title.format(**fill), desc.format(**fill)

    r = random.random()
    if r < 0.8:
        reporter = random.choice(REPORTERS)
    elif r < 0.95:
        reporter = random.choice([s for s, _ in SUPERVISORS])
    else:
        reporter = random.choice(ADMIN_USERS)
    needs_sup = role_of(reporter) == "officer"
    sup = SUPERVISOR_OF.get(reporter)

    # Anchor (occurred_at) and the minutes available after it before "now"
    if age == 0:
        minutes_ago = random.randint(40, 600)
        w(f"SET @o = NOW() - INTERVAL {minutes_ago} MINUTE;")
        budget = minutes_ago - 5
    else:
        hour = random.choices(range(24), weights=HOUR_WEIGHTS)[0]
        w(f"SET @o = TIMESTAMP(CURDATE() - INTERVAL {age} DAY, '{hour:02d}:{random.randint(0, 59):02d}:00');")
        budget = (age - 1) * 1440  # safe lower bound on minutes between @o and now
        if age == 1:
            # yesterday: at least (24 - hour) hours have passed
            budget = (24 - hour) * 60 - 60

    t = 0
    def step(lo, hi):
        """Advance the clock by lo..hi minutes, but never past the budget. Returns None if out of time."""
        global t
        if t + lo > budget:
            return None
        t = min(t + random.randint(lo, hi), budget)
        return t

    reported = step(5, 90) or 0
    events = [(reported, reporter, "SUBMITTED", None)]
    comments = []
    status, assignee, resolution, resolved_at = "OPEN", None, None, None
    sup_rev = adm_rev = None

    # How far along this report gets, older = further
    progress = min(1.0, age / 20) * random.uniform(0.6, 1.15)

    # Reviews
    if needs_sup and progress > 0.15 and random.random() < 0.92 and (x := step(30, 600)) is not None:
        if random.random() < 0.1:  # admin got to it first
            adm_rev = (x, random.choice(ADMIN_USERS))
        else:
            sup_rev = (x, sup)
    if progress > 0.35 and random.random() < 0.85 and adm_rev is None and (not needs_sup or sup_rev) \
            and (x := step(60, 1800)) is not None:
        adm_rev = (x, random.choice(ADMIN_USERS))

    # Assignment and status work
    manager = sup if sup else random.choice([s for s, _ in SUPERVISORS])
    if progress > 0.1 and random.random() < 0.7 and (x := step(10, 240)) is not None:
        pool = TEAM.get(manager, []) + [manager]
        assignee = random.choice(pool)
        events.append((x, manager, "ASSIGNED", assignee))
        counts["assigned"] += 1
    worker = assignee or manager
    if progress > 0.2 and random.random() < 0.85 and (x := step(15, 600)) is not None:
        status = "IN_PROGRESS"; events.append((x, worker, "STATUS_CHANGED", status))
        if random.random() < 0.4 and (x := step(10, 300)) is not None:
            comments.append((x, worker))
        if progress > 0.5 and random.random() < 0.85 and (x := step(60, 2880)) is not None:
            status = "RESOLVED"; resolution = random.choice(RESOLUTIONS); resolved_at = x
            events.append((x, worker, "STATUS_CHANGED", status))
            if progress > 0.75 and random.random() < 0.8 and (x := step(60, 2880)) is not None:
                closer = random.choice([manager] + ADMIN_USERS)
                status = "CLOSED"; events.append((x, closer, "STATUS_CHANGED", status))
                if random.random() < 0.05 and (x := step(60, 600)) is not None:
                    # occasionally reopened for more work
                    status = "OPEN"; resolved_at = None
                    events.append((x, closer, "STATUS_CHANGED", "OPEN"))

    # Extra comments from people who can see the report
    viewers = [reporter, manager] + ADMIN_USERS + ([assignee] if assignee else [])
    for _ in range(random.choices([0, 1, 2, 3], weights=[5, 4, 2, 1])[0]):
        if (x := step(5, 400)) is not None:
            comments.append((x, random.choice(viewers)))
        t = max(e[0] for e in events)  # comments can interleave with earlier work

    for rev, kind in ((sup_rev, "SUPERVISOR_REVIEWED"), (adm_rev, "ADMIN_REVIEWED")):
        if rev:
            events.append((rev[0], rev[1], kind, None))

    def at(m):
        return f"@o + INTERVAL {m} MINUTE"

    cols = "title, description, severity, status, occurred_at, reported_at, resolved_at, location_id, type_id, reported_by, assigned_to, resolution, requires_supervisor_review, supervisor_reviewed_at, supervisor_reviewed_by, reviewed_at, reviewed_by"
    vals = [
        q(title), q(desc), q(sev), q(status), "@o", at(reported),
        at(resolved_at) if resolved_at is not None else "NULL",
        LOC_VAR[loc], TYPE_VAR[itype], var(reporter),
        var(assignee) if assignee else "NULL",
        q(resolution) if resolution else "NULL",
        "TRUE" if needs_sup else "FALSE",
        at(sup_rev[0]) if sup_rev else "NULL", var(sup_rev[1]) if sup_rev else "NULL",
        at(adm_rev[0]) if adm_rev else "NULL", var(adm_rev[1]) if adm_rev else "NULL",
    ]
    w(f"INSERT INTO incidents ({cols}) VALUES ({', '.join(vals)});")
    w("SET @i = LAST_INSERT_ID();")
    ev_rows = []
    for m, actor, typ, detail in sorted(events, key=lambda e: e[0]):
        d = "NULL"
        if typ == "ASSIGNED":
            d = name_expr(detail)
        elif detail:
            d = q(detail)
        ev_rows.append(f"(@i, {var(actor)}, '{typ}', {d}, {at(m)})")
    w("INSERT INTO incident_events (incident_id, actor_id, type, detail, created_at) VALUES " + ", ".join(ev_rows) + ";")
    counts["events"] += len(ev_rows)
    if comments:
        rows = [f"(@i, {var(a)}, {q(random.choice(COMMENTS_BY_ROLE[role_of(a)]))}, {at(m)})" for m, a in sorted(comments)]
        w("INSERT INTO incident_comments (incident_id, author_id, body, created_at) VALUES " + ", ".join(rows) + ";")
        counts["comments"] += len(rows)
    counts["statuses"][status] = counts["statuses"].get(status, 0) + 1

# A retired location, to show the Locations & types page
w("INSERT INTO locations (name, building, floor, active) SELECT 'Old Annex', 'Annex', 'G', FALSE FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM locations WHERE name = 'Old Annex');")

path = Path(__file__).resolve().parent.parent / "backend/src/main/resources/db/demo/demo-data.sql"
path.parent.mkdir(parents=True, exist_ok=True)
path.write_text("\n".join(out) + "\n", encoding="utf-8")
print(f"wrote {path} ({len(out)} lines)", counts)
