<!-- AI-generated (Claude, Claude Opus 5.5), reviewed by Rob -->
# Sample Client: `lab`

`lab` is a command-line tool for research labs that share CPUs and GPUs. It is a separate program that uses the Resource Allocator service only through its HTTP API, the same way any outside client would. It shares no code with the service.

- The **lab admin** registers the lab with the service (which gives the lab its API key), adds the lab's machines, sets the lab's usage limits, and takes machines offline or removes them.
- **Lab members** join with the key the admin shares. They submit jobs, check their status, watch the queue, and cancel jobs they no longer need.

Each lab is one **client** of the service. Many labs can use the same service at once, from any number of machines, and each sees only its own machines and jobs.

**Independence from the service.** The client depends only on the HTTP endpoints and JSON fields documented in the main [README](../README.md#api-endpoints). It shares no code with the service, never touches its database, and gets the service's address from `--url`. Any other service that implements the same endpoints would work with it unchanged.

## Requirements

- A JDK, version 17 or newer (the same one the service needs). There are no other dependencies: the client uses the JDK's built-in HTTP client and a small JSON reader of its own (`Json.java`).
- A running service: locally (see the main [README](../README.md#to-set-up-and-run-locally)) or a deployed copy.

## Building and Running

From the repository root:

```
client/lab help
```

`client/lab` is a small script. The first time it runs, it compiles the client into `client/build/` (which git ignores), and it recompiles whenever a source file changes. To build by hand instead:

```
javac --release 17 -d client/build/classes $(find client/src -name '*.java')
java -cp client/build/classes labcli.LabCli help
```

On Windows, use Git Bash or WSL to run `client/lab`, or the two commands above with the file list written out.

The examples below write `lab` for short. To type it that way, run `alias lab="$PWD/client/lab"` from the repository root.

The client talks to `http://localhost:8080` unless told otherwise. To use another deployment, pass `--url <url>` to `register` or `join` (it is then saved in the profile, so later commands use it too), or set `LAB_URL`.

## Connecting to the Service in the Cloud

The service is deployed on Google Cloud Run (see [DEPLOY.md](../docs/DEPLOY.md)) at:

```
https://resource-allocator-869898224303.us-east4.run.app
```

Nothing has to run locally except the client itself. On each laptop, give the URL once, when registering or joining:

```
client/lab register my-lab --max-cpus 4 --max-gpus 1 \
  --url https://resource-allocator-869898224303.us-east4.run.app
```

Every later command on that profile goes to the cloud service. To use the cloud for one command only, or for the end-to-end test, set `LAB_URL` instead:

```
export LAB_URL=https://resource-allocator-869898224303.us-east4.run.app
client/e2e.sh "$LAB_URL"
```

The first request after the service has been idle can take several seconds while Cloud Run starts an instance. The client waits up to 60 seconds for a response.

## Commands

| Command | Who | Service call |
|---|---|---|
| `lab register <lab> --max-cpus N --max-gpus N [--name NAME]` | admin | `POST /clients` |
| `lab join <lab> --key KEY [--name NAME]` | member | `GET /resources` (to check the key) |
| `lab whoami [--show-key]` | anyone | none (reads the local profile) |
| `lab add cpu --mem GB --cores N [--offline]` | admin | `POST /resources` |
| `lab add gpu --mem GB [--offline]` | admin | `POST /resources` |
| `lab offline <id>`, `lab online <id>` | admin | `PATCH /resources/{id}` |
| `lab remove <id>` | admin | `DELETE /resources/{id}` |
| `lab limits [--max-cpus N] [--max-gpus N]` | admin | `PATCH /clients/me` |
| `lab resources [--type cpu\|gpu]` | anyone | `GET /resources` |
| `lab submit gpu --mem GB --hours H [--units N]` | anyone | `POST /jobs` |
| `lab submit cpu --mem GB --cores N --hours H [--units N]` | anyone | `POST /jobs` |
| `lab status <jobId>` | anyone | `GET /jobs/{id}` |
| `lab queue [--status S] [--type T] [--limit N] [--mine]` | anyone | `GET /jobs/queue` |
| `lab mine` | anyone | `GET /jobs/queue`, showing only jobs submitted from this profile |
| `lab cancel <jobId>` | anyone | `DELETE /jobs/{id}` |
| `lab watch [--every SECONDS]` | anyone | `GET /resources` and `GET /jobs/queue`, repeated |

Every command except `register` sends the lab's API key in the `X-API-Key` header.

**Errors.** When the service refuses a request, the client prints its status and the service's own explanation, e.g. `Error 409 Conflict: Job 7 is running and cannot be deleted.` (plus each invalid field for a `400` from body validation). Exit codes: `0` success, `1` the service refused the request, `2` the command was typed wrong, `3` the service could not be reached.

## Profiles: Several People and Labs on One Machine

`register` and `join` save a **profile** in `~/.labcli/<profile>.properties`: the service URL, the lab's API key, the lab name, and the role (admin or member). Pick one with `--profile NAME` or `LAB_PROFILE=NAME`; the default profile is `default`. `LAB_HOME` moves the folder, which the end-to-end test uses to stay out of your own.

So two people, or two labs, can use the client side by side, each in their own terminal:

```
# Terminal 1: lab A's admin
export LAB_PROFILE=a-admin
lab register lab-a --max-cpus 4 --max-gpus 1
lab add gpu --mem 80

# Terminal 2: a member of lab A, using the key printed above
export LAB_PROFILE=a-bob
lab join lab-a --key <KEY> --name Bob
lab submit gpu --mem 40 --hours 2
lab watch

# Terminal 3: lab B, a different client of the service
export LAB_PROFILE=b-admin
lab register lab-b --max-cpus 2 --max-gpus 2
lab queue          # empty: lab A's jobs are invisible here
```

## Multiple Client Instances and How the Service Tells Them Apart

An **instance** is one copy of `lab` running on someone's laptop with one profile. Any number of instances can run at the same time, on the same machine or on different machines, all talking to the one service in the cloud.

**The service tells instances apart by API key, not by machine.** Every request except `POST /clients` must carry an `X-API-Key` header. The service hashes the key, looks up the organization it belongs to, and attaches that organization to the request before any endpoint code runs.
- **Each key is its own identity.** Each `lab register` creates a new organization in the service, which returns a new key; the service stores only the key's hash.
- **Data is tracked per key.** Every machine (`POST /resources`) and every job (`POST /jobs`) is stored with the ID of the organization whose key created it. Every read, update and delete is filtered by that ID.
- **Other organizations' data looks like it doesn't exist.** Asking for another organization's job or machine by ID returns `404 Not Found`, so one instance can't see, cancel or remove another's data, even by guessing IDs. Usage limits and the job queue are per organization too.
- **Where a request comes from doesn't matter.** The IP address and the machine are never used. The same key sent from any laptop is the same client, and two different keys on one laptop are two different clients.

**Instances for different labs** (different keys) are completely separate, whichever machines they run on.

**Instances for the same lab** share the lab's key on purpose, the way people share a lab account. A lab's members need to see and use the same machines, limits and queue, so the service tracks their data together, as the lab's. Within a lab:
- Each instance keeps its own list of the job IDs it submitted (`~/.labcli/<profile>.jobs`). That's how `lab mine` and the `*` in `lab queue` show which jobs came from that instance.
- The service itself does not record which member submitted a job. If a deployment needs the service to separate every instance, give each instance its own lab, using `lab register` instead of `lab join`.

**Many instances at once.** Requests from many instances can arrive at the same time. The service locks the organization's database row whenever it assigns machines to jobs, so two instances of the same lab can't both get the same GPU or push the lab past its limit. The service's `ConcurrencyIT` integration tests check this on PostgreSQL. Step 6 of the end-to-end test below checks it through the client, with two labs submitting jobs in parallel.

## Admin and Member Roles: What Is and Isn't Enforced

The service knows labs, not people. The **admin/member distinction is kept by this client only**:

- A member profile refuses admin commands (`add`, `offline`, `online`, `remove`, `limits`) with "Only the lab admin can do this." This prevents mistakes, but it isn't security: anyone with the lab's key could call those endpoints directly.
- "Your jobs" (`lab mine`, and the `*` in `lab queue`) are tracked in `~/.labcli/<profile>.jobs` on that machine. The service does not record who submitted a job.

Per-person accounts would need the service to issue separate keys with roles. That is a possible extension, not part of this iteration.

**Keep the key private.** The profile file stores the API key in plain text, readable by your user account. The service can't show a lost key again; register a new lab if it is lost.

## End-to-End Test and Demo

`client/e2e.sh` runs the client against a live service and checks the results (30 checks). It registers two new labs with unique names, so it can be run repeatedly against the same database, and keeps its profiles in a temporary folder.

```
./mvnw spring-boot:run          # in one terminal: start the service
client/e2e.sh                   # in another: run the test (localhost:8080)
client/e2e.sh <service-url>     # or against a deployed service
PAUSE=1 client/e2e.sh           # demo mode: wait for Enter between steps
```

What it covers:

1. Lab A's admin registers and adds a GPU and a CPU.
2. A member joins with the key; a wrong key is refused (`401`); the member can't add machines.
3. The member submits two GPU jobs: the first runs, the second waits, and `lab queue` explains why (the lab is at its GPU limit).
4. Bad requests get clear errors: too many units (`400`), a CPU job without cores (`400`), cancelling a running job (`409`), removing or taking offline a GPU in use (`409`).
5. Lab B, a second client, sees an empty queue and no machines, and gets `404` for lab A's job and GPU.
6. Both labs submit three jobs at the same time, in parallel. Each lab still has exactly one running job on its one GPU, and only its own jobs.
7. A queued job is cancelled, and the admin raises the GPU limit.

It prints `PASS`/`FAIL` for each check and exits non-zero if any fail.

### Manual Checklist: Instances on Different Machines

`e2e.sh` runs every instance on one machine. This checklist repeats the key parts with instances on **three laptops** (A1, A2, B) against the cloud service, to show that machines don't matter, only keys do. On every laptop, first run `export LAB_URL=https://resource-allocator-869898224303.us-east4.run.app` and `alias lab="$PWD/client/lab"` from the repository root. Use a fresh lab name each time (e.g. add the date), because lab names must be unique.

| # | Laptop | Command | Expected outcome |
|---|---|---|---|
| 1 | A1 | `lab register lab-a-<date> --max-cpus 4 --max-gpus 1` | `Registered lab ...`, then the lab's API key. Send the key to A2. |
| 2 | A1 | `lab add gpu --mem 80` | `Added GPU with 80GB as resource <G>.` |
| 3 | A2 | `lab join lab-a-<date> --key <key from step 1>` | `Joined lab ... as a member.` |
| 4 | A2 | `lab resources` | Lists GPU `<G>` as `AVAILABLE`: A2 sees the machine A1 added. |
| 5 | A2 | `lab submit gpu --mem 40 --hours 1` | `Job <J1> is RUNNING on resource(s) [<G>] ...` |
| 6 | A1 | `lab queue` | Shows job `<J1>` as `RUNNING`, with no `*` (it was submitted from A2). |
| 7 | A1 and A2 at once | `lab submit gpu --mem 40 --hours 1` on both | Both print `Job <id> is QUEUED.` with two different IDs. |
| 8 | A1 | `lab queue` | 1 running, 2 queued, each waiting because "lab is at its usage limit". The `*` marks only A1's job. |
| 9 | B | `lab register lab-b-<date> --max-cpus 2 --max-gpus 1` then `lab queue` | `(no jobs)` and `0 queued, 0 running`: lab B can't see lab A. |
| 10 | B | `lab status <J1>` and `lab remove <G>` | Both print `Error 404 Not Found`: lab A's job and GPU look nonexistent to lab B. |
| 11 | A2 | `lab cancel <J1>` | `Error 409 Conflict: Job <J1> is running and cannot be deleted.` |
| 12 | A1 | `lab cancel <one of the queued IDs from step 7>` | `Cancelled job <id>.` |

## Source Files

All in `client/src/labcli/`:

| File | What it does |
|---|---|
| `LabCli.java` | Entry point: reads the command, calls the service, prints the result |
| `ApiClient.java` | Sends HTTP requests with the API key, and turns error responses into `ApiException`s |
| `Profile.java` | Saves and loads profiles and the local list of submitted jobs |
| `Args.java` | Parses `--option value` arguments and rejects unknown options |
| `Json.java` | Minimal JSON reader and writer |
