// AI-generated (Claude, Claude Opus 5.5), reviewed by Rob
package labcli;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * {@code lab}: a command-line tool for a research lab that shares CPUs and
 * GPUs through the Resource Allocator service.
 *
 * <p>The lab admin registers the lab (getting its API key), adds the lab's
 * machines, and takes them offline or removes them. Lab members join with
 * the key the admin shares, submit jobs, and watch the queue. Each lab is
 * one client of the service: its API key keeps its machines and jobs
 * separate from every other lab's.
 */
public final class LabCli {

    /** Where the service runs if no URL is given. */
    static final String DEFAULT_URL = "http://localhost:8080";

    /** Exit code for a request the service refused. */
    static final int EXIT_SERVICE_ERROR = 1;

    /** Exit code for a mistyped command. */
    static final int EXIT_USAGE = 2;

    /** Exit code when the service could not be reached. */
    static final int EXIT_UNREACHABLE = 3;

    /** Options that take no value. */
    private static final Set<String> SWITCHES =
            Set.of("offline", "show-key", "mine", "help");

    /** How times are shown: local time, minute precision. */
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("MMM d HH:mm", Locale.US)
                    .withZone(ZoneId.systemDefault());

    /** Parsed arguments. */
    private final Args args;

    /** The profile this run uses. */
    private final Profile profile;

    /** The service URL this run uses. */
    private final String url;

    private LabCli(final Args args, final Profile profile, final String url) {
        this.args = args;
        this.profile = profile;
        this.url = url;
    }

    /**
     * Runs one command and exits with its status.
     *
     * @param argv the command and its options
     */
    public static void main(final String[] argv) {
        System.exit(run(argv));
    }

    /**
     * Runs one command.
     *
     * @param argv the command and its options
     * @return the exit status: 0 on success
     */
    static int run(final String[] argv) {
        try {
            Args args = new Args(argv, SWITCHES);
            String command = args.positional(0);
            if (command == null || "help".equals(command)
                    || args.flag("help")) {
                printHelp();
                return 0;
            }
            String profileName = firstNonBlank(args.option("profile"),
                    System.getenv("LAB_PROFILE"), "default");
            Profile profile = Profile.load(profileName);
            String url = firstNonBlank(args.option("url"),
                    System.getenv("LAB_URL"), profile.getUrl(), DEFAULT_URL);
            return new LabCli(args, profile, url).dispatch(command);
        } catch (Args.UsageException | IllegalArgumentException ex) {
            System.err.println("Error: " + ex.getMessage());
            System.err.println("Run 'lab help' for usage.");
            return EXIT_USAGE;
        } catch (ApiClient.ApiException ex) {
            printServiceError(ex);
            return ex.getStatus() == 0 ? EXIT_UNREACHABLE : EXIT_SERVICE_ERROR;
        } catch (IllegalStateException ex) {
            System.err.println("Error: " + ex.getMessage());
            return EXIT_SERVICE_ERROR;
        }
    }

    private int dispatch(final String command) {
        switch (command) {
            case "register":
                register();
                break;
            case "join":
                join();
                break;
            case "whoami":
                whoami();
                break;
            case "add":
                addResource();
                break;
            case "resources":
                listResources();
                break;
            case "online":
                setOnline(true);
                break;
            case "offline":
                setOnline(false);
                break;
            case "remove":
                removeResource();
                break;
            case "limits":
                changeLimits();
                break;
            case "submit":
                submitJob();
                break;
            case "status":
                jobStatus();
                break;
            case "queue":
                showQueue(args.flag("mine"));
                break;
            case "mine":
                showQueue(true);
                break;
            case "cancel":
                cancelJob();
                break;
            case "watch":
                watch();
                break;
            default:
                throw new Args.UsageException(
                        "Unknown command '" + command + "'.");
        }
        return 0;
    }

    // ------------------------------------------------------------------
    // Setting up: register (admin) and join (member)
    // ------------------------------------------------------------------

    /** {@code lab register <lab> --max-cpus N --max-gpus N [--name NAME]}. */
    private void register() {
        String lab = args.requirePositional(1, "lab name");
        int maxCpus = args.requireInt("max-cpus");
        int maxGpus = args.requireInt("max-gpus");
        String name = args.option("name");
        args.rejectUnknown();
        refuseIfSetUp();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("orgName", lab);
        body.put("maxCpus", maxCpus);
        body.put("maxGpus", maxGpus);
        Map<String, Object> created = asMap(
                new ApiClient(url, null).post("/clients", body));

        profile.setUrl(url);
        profile.setApiKey(str(created, "apiKey"));
        profile.setLab(lab);
        profile.setRole(Profile.ADMIN);
        if (name != null) {
            profile.setMember(name);
        }
        profile.save();

        System.out.println("Registered lab '" + lab + "' (id "
                + str(created, "id") + ") with limits: "
                + maxCpus + " CPUs, " + maxGpus + " GPUs at a time.");
        System.out.println("Saved as profile '" + profile.getName()
                + "' (admin).");
        System.out.println();
        System.out.println("Lab API key (shown once by the service; "
                + "share it only with lab members):");
        System.out.println("  " + profile.getApiKey());
        System.out.println();
        System.out.println("Members join with:");
        System.out.println("  lab join " + lab + " --key "
                + profile.getApiKey() + " --url " + url
                + " --profile <their-profile>");
    }

    /** {@code lab join <lab> --key KEY [--name NAME]}. */
    private void join() {
        String lab = args.requirePositional(1, "lab name");
        String key = args.option("key");
        String name = args.option("name");
        args.rejectUnknown();
        if (key == null || key.isBlank()) {
            throw new Args.UsageException("Missing --key (ask your lab "
                    + "admin for the lab's API key).");
        }
        refuseIfSetUp();

        // Check the key before saving it: an unknown key gets a 401.
        new ApiClient(url, key).get("/resources", Map.of());

        profile.setUrl(url);
        profile.setApiKey(key);
        profile.setLab(lab);
        profile.setRole(Profile.MEMBER);
        if (name != null) {
            profile.setMember(name);
        }
        profile.save();
        System.out.println("Joined lab '" + lab + "' as a member. Saved as "
                + "profile '" + profile.getName() + "'.");
    }

    /** {@code lab whoami [--show-key]}. */
    private void whoami() {
        boolean showKey = args.flag("show-key");
        args.rejectUnknown();
        requireSetUp();
        String key = profile.getApiKey();
        System.out.println("Profile: " + profile.getName());
        System.out.println("Lab:     " + profile.getLab());
        System.out.println("Role:    " + profile.getRole()
                + (profile.getMember() == null
                        ? "" : " (" + profile.getMember() + ")"));
        System.out.println("Service: " + url);
        System.out.println("API key: " + (showKey ? key
                : key.substring(0, Math.min(6, key.length()))
                        + "... (use --show-key to see it all)"));
    }

    // ------------------------------------------------------------------
    // Admin: machines and limits
    // ------------------------------------------------------------------

    /** {@code lab add cpu|gpu --mem GB [--cores N] [--offline]}. */
    private void addResource() {
        String type = resourceType(args.requirePositional(1,
                "resource type (cpu or gpu)"));
        int mem = args.requireInt("mem");
        Integer cores = args.intOption("cores");
        boolean offline = args.flag("offline");
        args.rejectUnknown();
        requireAdmin();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("resourceType", type);
        body.put("memoryGb", mem);
        body.put("cores", cores);
        body.put("online", !offline);
        Map<String, Object> created = asMap(api().post("/resources", body));
        System.out.println("Added " + describeResource(created)
                + " as resource " + str(created, "id") + ".");
    }

    /** {@code lab online <id>} and {@code lab offline <id>}. */
    private void setOnline(final boolean online) {
        long id = args.requireId(1, "resource ID");
        args.rejectUnknown();
        requireAdmin();
        Map<String, Object> updated = asMap(api().patch("/resources/" + id,
                Map.of("online", online)));
        System.out.println("Resource " + id + " (" + describeResource(updated)
                + ") is now " + (online ? "online" : "offline") + ".");
    }

    /** {@code lab remove <id>}. */
    private void removeResource() {
        long id = args.requireId(1, "resource ID");
        args.rejectUnknown();
        requireAdmin();
        Map<String, Object> deleted = asMap(api().delete("/resources/" + id));
        System.out.println("Removed resource "
                + str(deleted, "deletedResourceId") + ".");
    }

    /** {@code lab limits [--max-cpus N] [--max-gpus N]}. */
    private void changeLimits() {
        Integer maxCpus = args.intOption("max-cpus");
        Integer maxGpus = args.intOption("max-gpus");
        args.rejectUnknown();
        requireAdmin();
        if (maxCpus == null && maxGpus == null) {
            throw new Args.UsageException(
                    "Give --max-cpus, --max-gpus, or both.");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("maxCpus", maxCpus);
        body.put("maxGpus", maxGpus);
        Map<String, Object> updated = asMap(api().patch("/clients/me", body));
        System.out.println("Limits for '" + str(updated, "orgName")
                + "' are now " + str(updated, "maxCpus") + " CPUs and "
                + str(updated, "maxGpus") + " GPUs at a time.");
    }

    // ------------------------------------------------------------------
    // Everyone: looking at resources and jobs
    // ------------------------------------------------------------------

    /** {@code lab resources [--type cpu|gpu]}. */
    private void listResources() {
        String type = args.option("type");
        args.rejectUnknown();
        requireSetUp();
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("resourceType", type == null ? null : resourceType(type));
        printResources(asMap(api().get("/resources", query)));
    }

    /** {@code lab submit cpu|gpu --mem GB --hours H [--units N] [--cores N]}. */
    private void submitJob() {
        String type = resourceType(args.requirePositional(1,
                "resource type (cpu or gpu)"));
        int mem = args.requireInt("mem");
        int hours = args.requireInt("hours");
        Integer units = args.intOption("units");
        Integer cores = args.intOption("cores");
        args.rejectUnknown();
        requireSetUp();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("resourceType", type);
        body.put("unitsRequested", units == null ? 1 : units);
        body.put("minMemoryGb", mem);
        body.put("minCores", cores);
        body.put("maxDurationHours", hours);
        Map<String, Object> job = asMap(api().post("/jobs", body));
        long jobId = num(job, "jobId");
        profile.rememberJob(jobId);

        String status = str(job, "status");
        if ("RUNNING".equals(status)) {
            System.out.println("Job " + jobId + " is RUNNING on resource(s) "
                    + job.get("resourceIds") + " until "
                    + time(job.get("leaseEnd")) + ".");
        } else {
            System.out.println("Job " + jobId + " is " + status
                    + ". Run 'lab queue' to see why it is waiting.");
        }
    }

    /** {@code lab status <jobId>}. */
    private void jobStatus() {
        long id = args.requireId(1, "job ID");
        args.rejectUnknown();
        requireSetUp();
        Map<String, Object> job = asMap(api().get("/jobs/" + id, Map.of()));
        System.out.println("Job " + str(job, "jobId") + ": "
                + str(job, "status"));
        System.out.println("  Needs:     " + num(job, "unitsRequested") + " "
                + str(job, "resourceType"));
        System.out.println("  Submitted: " + time(job.get("submittedAt")));
        System.out.println("  Started:   " + time(job.get("startedAt")));
        System.out.println("  Lease end: " + time(job.get("leaseEnd")));
        System.out.println("  Resources: " + job.get("resourceIds"));
    }

    /** {@code lab queue [--status S] [--type T] [--limit N] [--mine]}. */
    private void showQueue(final boolean mineOnly) {
        String status = args.option("status");
        String type = args.option("type");
        Integer limit = args.intOption("limit");
        args.rejectUnknown();
        requireSetUp();
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("status", status);
        query.put("resourceType", type == null ? null : resourceType(type));
        query.put("limit", limit);
        printQueue(asMap(api().get("/jobs/queue", query)), mineOnly);
    }

    /** {@code lab cancel <jobId>}. */
    private void cancelJob() {
        long id = args.requireId(1, "job ID");
        args.rejectUnknown();
        requireSetUp();
        Map<String, Object> deleted = asMap(api().delete("/jobs/" + id));
        profile.forgetJob(id);
        System.out.println("Cancelled job " + str(deleted, "deletedJobId")
                + ".");
    }

    /** {@code lab watch [--every SECONDS] [--times N]}. */
    private void watch() {
        Integer every = args.intOption("every");
        Integer times = args.intOption("times");
        args.rejectUnknown();
        requireSetUp();
        int seconds = every == null ? 5 : Math.max(1, every);
        boolean ansi = System.console() != null;
        for (int i = 0; times == null || i < times; i++) {
            Map<String, Object> resources =
                    asMap(api().get("/resources", Map.of()));
            Map<String, Object> queue =
                    asMap(api().get("/jobs/queue", Map.of()));
            if (ansi) {
                System.out.print("\033[H\033[2J"); // clear the screen
            }
            System.out.println("Lab '" + profile.getLab() + "' at "
                    + TIME.format(Instant.now()) + " (every " + seconds
                    + "s, Ctrl-C to stop)");
            System.out.println();
            printResources(resources);
            System.out.println();
            printQueue(queue, false);
            System.out.flush();
            if (times != null && i == times - 1) {
                break;
            }
            try {
                Thread.sleep(seconds * 1000L);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    // ------------------------------------------------------------------
    // Printing
    // ------------------------------------------------------------------

    private void printResources(final Map<String, Object> response) {
        List<?> resources = (List<?>) response.get("resources");
        if (resources.isEmpty()) {
            System.out.println("No resources yet. The lab admin adds them "
                    + "with 'lab add'.");
        } else {
            System.out.printf("%-5s %-4s %-7s %-6s %-10s %s%n",
                    "ID", "TYPE", "MEMORY", "CORES", "STATUS", "JOB");
            for (Object item : resources) {
                Map<String, Object> r = asMap(item);
                System.out.printf("%-5s %-4s %-7s %-6s %-10s %s%n",
                        str(r, "id"), str(r, "resourceType"),
                        str(r, "memoryGb") + "GB",
                        r.get("cores") == null ? "-" : str(r, "cores"),
                        str(r, "status"),
                        r.get("runningJobId") == null
                                ? "-" : str(r, "runningJobId"));
            }
        }
        Map<String, Object> summary = asMap(response.get("summary"));
        System.out.println();
        printUsage("CPU", asMap(summary.get("cpu")));
        printUsage("GPU", asMap(summary.get("gpu")));
    }

    private static void printUsage(final String type,
            final Map<String, Object> usage) {
        System.out.println(type + ": " + num(usage, "inUse") + " of "
                + num(usage, "limit") + " in use, "
                + num(usage, "remaining") + " more allowed, "
                + num(usage, "freeResources") + " free machine(s)");
    }

    private void printQueue(final Map<String, Object> response,
            final boolean mineOnly) {
        Set<Long> mine = profile.myJobs();
        List<?> jobs = (List<?>) response.get("jobs");
        int shown = 0;
        System.out.printf("%-6s %-8s %-20s %-5s %-4s %s%n",
                "JOB", "STATUS", "NEEDS", "HOURS", "POS", "DETAILS");
        for (Object item : jobs) {
            Map<String, Object> job = asMap(item);
            long id = num(job, "jobId");
            boolean isMine = mine.contains(id);
            if (mineOnly && !isMine) {
                continue;
            }
            shown++;
            Map<String, Object> need = asMap(job.get("requiredResources"));
            System.out.printf("%-6s %-8s %-20s %-5s %-4s %s%n",
                    id + (isMine ? "*" : ""),
                    str(job, "status"),
                    describeNeed(need),
                    num(need, "maxDurationHours"),
                    job.get("queuePosition") == null
                            ? "-" : str(job, "queuePosition"),
                    details(job));
        }
        if (shown == 0) {
            System.out.println(mineOnly
                    ? "(no jobs submitted from this profile)"
                    : "(no jobs)");
        }
        Map<String, Object> summary = asMap(response.get("summary"));
        System.out.println();
        System.out.println("Lab totals: " + num(summary, "queued")
                + " queued, " + num(summary, "running") + " running, "
                + num(summary, "done") + " done."
                + (mine.isEmpty() ? "" : "  * = submitted from this profile"));
    }

    private static String details(final Map<String, Object> job) {
        String status = str(job, "status");
        if ("RUNNING".equals(status)) {
            return "lease ends " + time(job.get("leaseEnd"));
        }
        if ("DONE".equals(status)) {
            return "finished";
        }
        if (Boolean.TRUE.equals(job.get("blocked"))) {
            String reason = str(job, "blockedReason");
            switch (reason) {
                case "NO_MATCHING_RESOURCE":
                    return "waiting: no online machine is big enough";
                case "RESOURCES_IN_USE":
                    return "waiting: matching machines are busy";
                case "EXCEEDS_USAGE_LIMIT":
                    return "waiting: lab is at its usage limit";
                default:
                    return "waiting: " + reason;
            }
        }
        return "about to start";
    }

    private static String describeNeed(final Map<String, Object> need) {
        String text = num(need, "unitsRequested") + " "
                + str(need, "resourceType") + " >="
                + num(need, "minMemoryGb") + "GB";
        if (need.get("minCores") != null) {
            text += " " + num(need, "minCores") + "c";
        }
        return text;
    }

    private static String describeResource(final Map<String, Object> r) {
        String text = str(r, "resourceType") + " with " + str(r, "memoryGb")
                + "GB";
        if (r.get("cores") != null) {
            text += ", " + str(r, "cores") + " cores";
        }
        return text;
    }

    private static void printServiceError(final ApiClient.ApiException ex) {
        if (ex.getStatus() == 0) {
            System.err.println("Error: " + ex.getMessage());
            return;
        }
        System.err.println("Error " + ex.getStatus() + " "
                + reasonPhrase(ex.getStatus()) + ": " + ex.getMessage());
        for (String fieldError : ex.getFieldErrors()) {
            System.err.println("  - " + fieldError);
        }
        if (ex.getStatus() == 401) {
            System.err.println("The saved API key was not accepted. "
                    + "Check 'lab whoami' and the --url.");
        }
    }

    private static String reasonPhrase(final int status) {
        switch (status) {
            case 400:
                return "Bad Request";
            case 401:
                return "Unauthorized";
            case 404:
                return "Not Found";
            case 409:
                return "Conflict";
            default:
                return "";
        }
    }

    private static void printHelp() {
        System.out.println(String.join(System.lineSeparator(),
                "lab: share a research lab's CPUs and GPUs through the "
                        + "Resource Allocator service",
                "",
                "Set up (once per person):",
                "  lab register <lab> --max-cpus N --max-gpus N [--name NAME]"
                        + "   admin: create the lab",
                "  lab join <lab> --key KEY [--name NAME]"
                        + "                     member: use the lab's key",
                "  lab whoami [--show-key]",
                "",
                "Admin (manage the lab's machines):",
                "  lab add cpu --mem GB --cores N [--offline]",
                "  lab add gpu --mem GB [--offline]",
                "  lab offline <resourceId>       lab online <resourceId>",
                "  lab remove <resourceId>",
                "  lab limits [--max-cpus N] [--max-gpus N]",
                "",
                "Everyone:",
                "  lab resources [--type cpu|gpu]",
                "  lab submit gpu --mem GB --hours H [--units N]",
                "  lab submit cpu --mem GB --cores N --hours H [--units N]",
                "  lab status <jobId>",
                "  lab queue [--status queued|running|done] [--type cpu|gpu]"
                        + " [--limit N] [--mine]",
                "  lab mine                       (jobs you submitted)",
                "  lab cancel <jobId>",
                "  lab watch [--every SECONDS]    (live view; Ctrl-C to stop)",
                "",
                "Options for any command:",
                "  --profile NAME   which saved setup to use (default "
                        + "'default', or $LAB_PROFILE)",
                "  --url URL        the service (default the profile's, "
                        + "$LAB_URL, or " + DEFAULT_URL + ")"));
    }

    // ------------------------------------------------------------------
    // Small helpers
    // ------------------------------------------------------------------

    private ApiClient api() {
        return new ApiClient(url, profile.getApiKey());
    }

    private void requireSetUp() {
        if (!profile.isSetUp()) {
            throw new IllegalStateException("Profile '" + profile.getName()
                    + "' is not set up. Run 'lab register' (lab admin) or "
                    + "'lab join' (lab member) first, or pick another "
                    + "--profile.");
        }
    }

    private void requireAdmin() {
        requireSetUp();
        if (!Profile.ADMIN.equals(profile.getRole())) {
            throw new IllegalStateException("Only the lab admin can do this. "
                    + "Profile '" + profile.getName() + "' is a member "
                    + "profile.");
        }
    }

    private void refuseIfSetUp() {
        if (profile.isSetUp()) {
            throw new IllegalStateException("Profile '" + profile.getName()
                    + "' is already set up for lab '" + profile.getLab()
                    + "'. Use another --profile.");
        }
    }

    private static String resourceType(final String type) {
        String upper = type.toUpperCase(Locale.ROOT);
        if (!"CPU".equals(upper) && !"GPU".equals(upper)) {
            throw new Args.UsageException("Resource type must be cpu or gpu, "
                    + "not '" + type + "'.");
        }
        return upper;
    }

    private static String firstNonBlank(final String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(final Object value) {
        if (!(value instanceof Map)) {
            throw new IllegalStateException(
                    "Unexpected response from the service: " + value);
        }
        return (Map<String, Object>) value;
    }

    private static String str(final Map<String, Object> map,
            final String key) {
        Object value = map.get(key);
        return value == null ? "-" : value.toString();
    }

    private static long num(final Map<String, Object> map, final String key) {
        Object value = map.get(key);
        if (!(value instanceof Number)) {
            throw new IllegalStateException("Expected a number for '" + key
                    + "' in the service's response, got " + value);
        }
        return ((Number) value).longValue();
    }

    private static String time(final Object isoInstant) {
        if (isoInstant == null) {
            return "-";
        }
        try {
            return TIME.format(Instant.parse(isoInstant.toString()));
        } catch (DateTimeParseException ex) {
            return isoInstant.toString();
        }
    }
}
