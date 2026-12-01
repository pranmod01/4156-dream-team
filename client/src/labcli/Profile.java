// AI-generated (Claude, Claude Opus 5.5), reviewed by Rob
package labcli;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;

/**
 * One saved connection to the service: which URL, which lab's API key,
 * and whether this person is the lab's admin or a member. Profiles live in
 * {@code ~/.labcli/<name>.properties} (or {@code $LAB_HOME}), so several
 * labs or people can use the tool on one machine at the same time.
 *
 * <p>The service only knows labs (organizations) and their API keys. The
 * admin/member role and the list of jobs "you" submitted are kept here,
 * on this machine only; the service does not enforce them.
 */
public final class Profile {

    /** The admin role: registered the lab and manages its resources. */
    public static final String ADMIN = "admin";

    /** The member role: submits and tracks jobs with the lab's key. */
    public static final String MEMBER = "member";

    /** Directory holding all profiles. */
    private final Path dir;

    /** Profile name, e.g. "default" or "lab-a". */
    private final String name;

    /** Saved settings. */
    private final Properties props = new Properties();

    private Profile(final Path dir, final String name) {
        this.dir = dir;
        this.name = name;
    }

    /**
     * Loads a profile, or returns an empty one if it was never saved.
     *
     * @param name the profile name
     * @return the profile
     */
    public static Profile load(final String name) {
        if (!name.matches("[A-Za-z0-9._-]+")) {
            throw new IllegalArgumentException("Profile names may only use "
                    + "letters, digits, '.', '_' and '-': " + name);
        }
        Profile profile = new Profile(profileDir(), name);
        Path file = profile.file();
        if (Files.exists(file)) {
            try (Reader in = Files.newBufferedReader(file,
                    StandardCharsets.UTF_8)) {
                profile.props.load(in);
            } catch (IOException ex) {
                throw new IllegalStateException(
                        "Could not read " + file + ": " + ex.getMessage(), ex);
            }
        }
        return profile;
    }

    private static Path profileDir() {
        String override = System.getenv("LAB_HOME");
        if (override != null && !override.isBlank()) {
            return Path.of(override);
        }
        return Path.of(System.getProperty("user.home"), ".labcli");
    }

    /**
     * Saves the profile to disk.
     */
    public void save() {
        try {
            Files.createDirectories(dir);
            try (Writer out = Files.newBufferedWriter(file(),
                    StandardCharsets.UTF_8)) {
                props.store(out, "labcli profile (contains an API key; "
                        + "keep it private)");
            }
        } catch (IOException ex) {
            throw new IllegalStateException(
                    "Could not save " + file() + ": " + ex.getMessage(), ex);
        }
    }

    /**
     * Reports whether this profile has been saved with an API key.
     *
     * @return true once register or join has run
     */
    public boolean isSetUp() {
        return getApiKey() != null;
    }

    /**
     * Remembers that this profile submitted a job, so {@code mine} and
     * {@code queue} can point it out. Stored on this machine only.
     *
     * @param jobId the new job's ID
     */
    public void rememberJob(final long jobId) {
        try {
            Files.createDirectories(dir);
            Files.writeString(jobsFile(), jobId + System.lineSeparator(),
                    StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
        } catch (IOException ex) {
            System.err.println("Warning: could not record job " + jobId
                    + " locally: " + ex.getMessage());
        }
    }

    /**
     * Returns the IDs of jobs submitted from this profile.
     *
     * @return job IDs, oldest first
     */
    public Set<Long> myJobs() {
        Set<Long> ids = new LinkedHashSet<>();
        if (!Files.exists(jobsFile())) {
            return ids;
        }
        try {
            for (String line : Files.readAllLines(jobsFile(),
                    StandardCharsets.UTF_8)) {
                if (!line.isBlank()) {
                    ids.add(Long.parseLong(line.trim()));
                }
            }
        } catch (IOException | NumberFormatException ex) {
            System.err.println("Warning: could not read " + jobsFile());
        }
        return ids;
    }

    /**
     * Forgets a job, e.g. after it is cancelled.
     *
     * @param jobId the job's ID
     */
    public void forgetJob(final long jobId) {
        Set<Long> ids = myJobs();
        if (!ids.remove(jobId)) {
            return;
        }
        List<String> lines = new ArrayList<>();
        for (Long id : ids) {
            lines.add(id.toString());
        }
        try {
            Files.write(jobsFile(), lines, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            System.err.println("Warning: could not update " + jobsFile());
        }
    }

    private Path file() {
        return dir.resolve(name + ".properties");
    }

    private Path jobsFile() {
        return dir.resolve(name + ".jobs");
    }

    /**
     * Returns the profile name.
     *
     * @return the name
     */
    public String getName() {
        return name;
    }

    /**
     * Returns the saved service URL.
     *
     * @return the URL, or null if none was saved
     */
    public String getUrl() {
        return props.getProperty("url");
    }

    /**
     * Sets the service URL.
     *
     * @param url the URL
     */
    public void setUrl(final String url) {
        props.setProperty("url", url);
    }

    /**
     * Returns the lab's API key.
     *
     * @return the key, or null
     */
    public String getApiKey() {
        return props.getProperty("apiKey");
    }

    /**
     * Sets the lab's API key.
     *
     * @param apiKey the key
     */
    public void setApiKey(final String apiKey) {
        props.setProperty("apiKey", apiKey);
    }

    /**
     * Returns the lab's name, as given at register or join.
     *
     * @return the lab name, or null
     */
    public String getLab() {
        return props.getProperty("lab");
    }

    /**
     * Sets the lab's name.
     *
     * @param lab the lab name
     */
    public void setLab(final String lab) {
        props.setProperty("lab", lab);
    }

    /**
     * Returns this person's role in the lab.
     *
     * @return {@link #ADMIN} or {@link #MEMBER}, or null
     */
    public String getRole() {
        return props.getProperty("role");
    }

    /**
     * Sets this person's role in the lab.
     *
     * @param role {@link #ADMIN} or {@link #MEMBER}
     */
    public void setRole(final String role) {
        props.setProperty("role", role);
    }

    /**
     * Returns the person's display name.
     *
     * @return the name, or null
     */
    public String getMember() {
        return props.getProperty("member");
    }

    /**
     * Sets the person's display name.
     *
     * @param member the name
     */
    public void setMember(final String member) {
        props.setProperty("member", member);
    }
}
