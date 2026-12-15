"""
DEVELOPMENT ONLY: creates a DISCOM officer test account with access to ONE region, then verifies
that it can see what that region allows and nothing else.

Safety:
  * Refuses to run unless the API base URL host is localhost / 127.0.0.1 / ::1.
  * Uses the normal APIs (invitation + activation + officer assignment). Nothing goes into a migration,
    so the account can never be created in another environment by deploying the app.
  * The officer's password is generated randomly and written only to a local file outside the
    project (default D:/orelse/dev_credentials/discom_officer.dev.txt). It is never printed.
  * The super-admin password is read from the environment variable ORELSE_DEV_ADMIN_PASSWORD; it is never printed.

Usage (PowerShell):
  $env:ORELSE_DEV_ADMIN_PASSWORD = '<local dev admin password>'
  python -I scripts/dev/create_dev_discom_officer.py
"""
import json
import os
import secrets
import string
import sys
import urllib.error
import urllib.parse
import urllib.request

BASE = os.environ.get("ORELSE_DEV_API", "http://localhost:8080/api/v1")
ADMIN_EMAIL = os.environ.get("ORELSE_DEV_ADMIN_EMAIL", "admin@orelse.com")
OFFICER_EMAIL = "dev-discom-officer@orelse.local"
CRED_FILE = os.environ.get("ORELSE_DEV_CRED_FILE", "D:/orelse/dev_credentials/discom_officer.dev.txt")
DISCOM_CODE = "ZZ-UITEST"
METRO_ORG = "a0000000-0000-0000-0000-000000000002"
METRO_SITE = "d5d6aa9a-a6a1-4419-ac17-9b435a9f7b93"

host = urllib.parse.urlparse(BASE).hostname
if host not in ("localhost", "127.0.0.1", "::1"):
    sys.exit(f"Refusing to run: {host} is not a local development host.")


def call(method, path, body=None, token=None, expect=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(BASE + path, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req) as r:
            status, payload = r.status, r.read()
    except urllib.error.HTTPError as e:
        status, payload = e.code, e.read()
    parsed = json.loads(payload) if payload else {}
    if expect is not None and status not in (expect if isinstance(expect, tuple) else (expect,)):
        sys.exit(f"{method} {path} -> {status}: {parsed.get('message')}")
    return status, parsed.get("data", parsed)


def items(d):
    return d["content"] if isinstance(d, dict) and "content" in d else d


def login(email, password):
    _, d = call("POST", "/auth/login", {"email": email, "password": password}, expect=200)
    return d["accessToken"]


admin_pw = os.environ.get("ORELSE_DEV_ADMIN_PASSWORD")
if not admin_pw:
    sys.exit("Set ORELSE_DEV_ADMIN_PASSWORD first.")
sa = login(ADMIN_EMAIL, admin_pw)

# --- fixture: the existing UI test DISCOM, two circles under zone Z1, one connection per circle ---
_, discoms = call("GET", "/discoms?size=100", token=sa, expect=200)
discom = next(d for d in items(discoms) if d["code"] == DISCOM_CODE)
_, regions = call("GET", f"/discoms/{discom['id']}/regions", token=sa, expect=200)
by_code = {r["code"]: r for r in regions}
z1 = by_code["Z1"]
for code in ("UT-C1", "UT-C2"):
    if code not in by_code:
        _, by_code[code] = call("POST", f"/discoms/{discom['id']}/regions",
                                {"level": "CIRCLE", "code": code, "name": f"UI test circle {code[-2:]}", "parentId": z1["id"]},
                                token=sa, expect=201)
c1, c2 = by_code["UT-C1"], by_code["UT-C2"]

_, conns = call("GET", "/electricity-connections?size=100", token=sa, expect=200)
existing = {c["consumerNumber"]: c for c in items(conns)}
for number, region in (("UITEST-0002", c1), ("UITEST-0003", c2)):
    if number not in existing:
        _, existing[number] = call("POST", "/electricity-connections", {
            "discomId": discom["id"], "regionId": region["id"], "organizationId": METRO_ORG, "siteId": METRO_SITE,
            "consumerNumber": number, "connectionTypeCode": "LT-COMM", "consumerCategoryCode": "LT-EV",
            "supplyVoltageKv": 0.415, "phase": 3, "sanctionedLoadKw": 60}, token=sa, expect=201)

# --- the officer account: invitation, then activation with a generated password ---
alphabet = string.ascii_letters + string.digits
officer_pw = "".join(secrets.choice(alphabet) for _ in range(20)) + "7a"
_, users = call("GET", "/users?size=100", token=sa, expect=200)
officer_user = next((u for u in items(users) if u["email"] == OFFICER_EMAIL), None)
if officer_user is None:
    _, inv = call("POST", "/users/invitations", {"email": OFFICER_EMAIL, "fullName": "Dev DISCOM Officer (UT-C1 only)",
                                                 "roles": ["DISCOM_OFFICER"]}, token=sa, expect=201)
    call("POST", "/auth/invitations/accept", {"token": inv["activationToken"], "password": officer_pw}, expect=200)
    os.makedirs(os.path.dirname(CRED_FILE), exist_ok=True)
    with open(CRED_FILE, "w", encoding="utf-8") as f:
        f.write(f"DEVELOPMENT ONLY - local database orelse_ev_mobility\nemail={OFFICER_EMAIL}\npassword={officer_pw}\n")
    officer_user_id = inv["userId"]
    print(f"Officer account created and activated; password written to {CRED_FILE}")
else:
    officer_user_id = officer_user["id"]
    with open(CRED_FILE, encoding="utf-8") as f:
        officer_pw = [l.split("=", 1)[1].strip() for l in f if l.startswith("password=")][0]
    print("Officer account already exists; reusing it.")

_, officers = call("GET", f"/discoms/{discom['id']}/officers", token=sa, expect=200)
if not any(o["userId"] == officer_user_id for o in officers):
    call("POST", f"/discoms/{discom['id']}/officers",
         {"userId": officer_user_id, "designation": "Dev test officer", "regionIds": [c1["id"]]}, token=sa, expect=201)

# --- verification ---
off = login(OFFICER_EMAIL, officer_pw)
results = []


def check(name, ok):
    results.append((name, ok))
    print(("PASS " if ok else "FAIL ") + name)


_, me = call("GET", "/auth/me", token=off, expect=200)
check("officer has only the DISCOM_OFFICER role", sorted(me.get("roles", [])) == ["DISCOM_OFFICER"])
_, ds = call("GET", "/discoms?size=100", token=off, expect=200)
check("officer sees only its own DISCOM", [d["code"] for d in items(ds)] == [DISCOM_CODE])
_, cs = call("GET", "/electricity-connections?size=100", token=off, expect=200)
check("officer lists only the connection in its circle (UITEST-0002)", sorted(c["consumerNumber"] for c in items(cs)) == ["UITEST-0002"])
check("officer can open the connection in its circle", call("GET", f"/electricity-connections/{existing['UITEST-0002']['id']}", token=off)[0] == 200)
check("other circle (UITEST-0003) is hidden (404)", call("GET", f"/electricity-connections/{existing['UITEST-0003']['id']}", token=off)[0] == 404)
check("parent zone record (UITEST-0001) is hidden (404)", call("GET", f"/electricity-connections/{existing['UITEST-0001']['id']}", token=off)[0] == 404)
_, rq = call("GET", "/discom-requests?size=100", token=off, expect=200)
check("zone-level request is not listed", len(items(rq)) == 0)
check("officer cannot create tenant connections (403)", call("POST", "/electricity-connections", {
    "discomId": discom["id"], "regionId": c1["id"], "organizationId": METRO_ORG, "consumerNumber": "UITEST-X",
    "connectionTypeCode": "LT-COMM", "consumerCategoryCode": "LT-EV", "supplyVoltageKv": 0.415, "phase": 3,
    "sanctionedLoadKw": 1}, token=off)[0] == 403)
check("officer cannot manage DISCOM master data (403)", call("POST", f"/discoms/{discom['id']}/regions",
      {"level": "CIRCLE", "code": "UT-HACK", "name": "x", "parentId": z1["id"]}, token=off)[0] == 403)
for path in ("/users", "/sites", "/chargers", "/sessions", "/finance", "/audit-logs", "/users/invitations"):
    check(f"organization data {path} is denied (403)", call("GET", path, token=off)[0] == 403)

failed = [n for n, ok in results if not ok]
print(f"{len(results) - len(failed)}/{len(results)} checks passed")
sys.exit(1 if failed else 0)
