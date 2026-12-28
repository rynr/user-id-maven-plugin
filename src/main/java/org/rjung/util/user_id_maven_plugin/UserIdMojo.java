package org.rjung.util.user_id_maven_plugin;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

/**
 * Set a property (default is {@code user.id}) to the user-id that is running
 * the maven-call.
 */
@Mojo(name = "user-id", defaultPhase = LifecyclePhase.INITIALIZE)
public class UserIdMojo extends AbstractMojo {

    private static final String PROPERTY_USER_NAME = "user.name";

    @Parameter(property = "passwdPath", defaultValue = "/etc/passwd")
    private String passwdPath;

    @Parameter(property = "columnSeparator", defaultValue = ":")
    private String columnSeparator;

    @Parameter(property = "usernameColumn", defaultValue = "0")
    private int usernameColumn;

    @Parameter(property = "uidColumn", defaultValue = "2")
    private int uidColumn;

    @Parameter(property = "defaultUid", defaultValue = "0")
    private String defaultUid;

    @Parameter(property = "propertyName", defaultValue = "user.id")
    private String propertyName;

    /**
     * Command that is called as {@code <idCommand> -u <username>} if the user
     * cannot be found in {@code passwdPath} (or the file does not exist). The
     * {@code id} command resolves users through the system's name service, so
     * this also covers users that are managed in LDAP or NIS. Set it to an
     * empty value to disable the fallback.
     */
    @Parameter(property = "idCommand", defaultValue = "id")
    private String idCommand;

    /**
     * Main execution-method providing the user-id from a given file with
     * {@code passwd}-structure.
     *
     * @throws MojoExecutionException
     *             Thrown if there are issues opening {@code passwdPath}
     */
    public void execute() throws MojoExecutionException {
        try {
            String userName = System.getProperty(PROPERTY_USER_NAME);
            String uid = getUid(userName);
            getLog().debug("setting property `user.id` to " + uid);
            System.setProperty(propertyName, uid);
        } catch (IOException e) {
            throw new MojoExecutionException(e.getMessage(), e);
        }
    }

    /**
     * Find the user-id of the given {@code userName}. First the
     * {@code passwdPath} is searched, then the {@code idCommand} is asked. If
     * neither knows the user, the {@code defaultUid} is returned.
     *
     * @param userName
     *            The username to search it's user-id for
     * @return The user-id of the found {@code userName} or the
     *         {@code defaultUid}
     * @throws IOException
     *             Thrown if there are issues reading {@code passwdPath}
     */
    String getUid(String userName) throws IOException {
        String uid = getUidFromPasswd(userName);
        if (uid == null) {
            uid = getUidFromIdCommand(userName);
        }
        return uid == null ? defaultUid : uid;
    }

    /**
     * Open the {@code passwdPath} and search for the entry which has the
     * parameter {@code userName} in the column {@code usernameColumn}. Of this
     * line, the column {@code uidColumn} is returned.
     *
     * @param userName
     *            The username to search it's user-id for
     * @return The user-id of the found {@code userName}, or {@code null} if
     *         the file does not exist or does not contain the user
     * @throws IOException
     *             Thrown if there are issues reading {@code passwdPath}
     */
    private String getUidFromPasswd(String userName) throws IOException {
        try (InputStream is = new FileInputStream(passwdPath);
                InputStreamReader isr = new InputStreamReader(is,
                        Charset.forName("ASCII"));
                BufferedReader reader = new BufferedReader(isr);) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] columns = line.split(columnSeparator);
                if (columns.length >= Math.max(usernameColumn, uidColumn)
                        && userName.equals(columns[usernameColumn])) {
                    return columns[uidColumn];
                }
            }
        } catch (FileNotFoundException e) {
            getLog().debug("cannot open " + passwdPath + ": " + e.getMessage());
        }
        return null;
    }

    /**
     * Run {@code <idCommand> -u <userName>} and return its output.
     *
     * @param userName
     *            The username to search it's user-id for
     * @return The user-id printed by the command, or {@code null} if the
     *         command is disabled, cannot be run or does not know the user
     */
    private String getUidFromIdCommand(String userName) {
        if (idCommand == null || idCommand.trim().isEmpty()) {
            return null;
        }
        try {
            Process process = new ProcessBuilder(idCommand, "-u", userName)
                    .redirectErrorStream(true).start();
            process.getOutputStream().close();
            String output;
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(),
                            Charset.forName("ASCII")))) {
                output = reader.readLine();
                while (reader.readLine() != null) {
                    // drain the remaining output
                }
            }
            if (process.waitFor() == 0 && output != null
                    && output.trim().matches("\\d+")) {
                return output.trim();
            }
            getLog().debug(idCommand + " does not know " + userName);
        } catch (IOException e) {
            getLog().debug("cannot run " + idCommand + ": " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return null;
    }

}
