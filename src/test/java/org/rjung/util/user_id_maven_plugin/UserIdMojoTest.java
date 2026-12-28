package org.rjung.util.user_id_maven_plugin;

import static org.junit.Assert.assertEquals;
import static org.junit.Assume.assumeTrue;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.lang.reflect.Field;
import java.nio.charset.Charset;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class UserIdMojoTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private UserIdMojo mojo;

    @Before
    public void setUp() throws Exception {
        assumeTrue("needs a unix-like system", File.separatorChar == '/');
        mojo = new UserIdMojo();
        set("passwdPath", "/etc/passwd");
        set("columnSeparator", ":");
        set("usernameColumn", 0);
        set("uidColumn", 2);
        set("defaultUid", "0");
        set("propertyName", "user.id");
        set("idCommand", "id");
    }

    @Test
    public void readsUidFromPasswdFile() throws Exception {
        set("passwdPath", passwd("alice:x:1234:1234::/home/alice:/bin/sh\n"));
        set("idCommand", script("echo 9999"));

        assertEquals("1234", mojo.getUid("alice"));
    }

    @Test
    public void asksIdCommandIfUserIsNotInPasswdFile() throws Exception {
        set("passwdPath", passwd("alice:x:1234:1234::/home/alice:/bin/sh\n"));
        set("idCommand", script("echo 4242"));

        assertEquals("4242", mojo.getUid("bob"));
    }

    @Test
    public void asksIdCommandIfPasswdFileDoesNotExist() throws Exception {
        set("passwdPath", new File(folder.getRoot(), "missing").getPath());
        set("idCommand", script("echo 4242"));

        assertEquals("4242", mojo.getUid("bob"));
    }

    @Test
    public void usesDefaultUidIfIdCommandDoesNotKnowTheUser() throws Exception {
        set("passwdPath", passwd(""));
        set("idCommand", script("echo \"id: 'bob': no such user\" >&2; exit 1"));
        set("defaultUid", "1000");

        assertEquals("1000", mojo.getUid("bob"));
    }

    @Test
    public void usesDefaultUidIfIdCommandCannotBeRun() throws Exception {
        set("passwdPath", passwd(""));
        set("idCommand", new File(folder.getRoot(), "no-such-command").getPath());
        set("defaultUid", "1000");

        assertEquals("1000", mojo.getUid("bob"));
    }

    @Test
    public void usesDefaultUidIfIdCommandIsDisabled() throws Exception {
        set("passwdPath", passwd(""));
        set("idCommand", "");
        set("defaultUid", "1000");

        assertEquals("1000", mojo.getUid("bob"));
    }

    @Test
    public void findsTheCurrentUserWithTheSystemIdCommand() throws Exception {
        set("passwdPath", passwd(""));
        String expected = run("id", "-u");
        assumeTrue("needs the id command", expected != null);

        assertEquals(expected,
                mojo.getUid(System.getProperty("user.name")));
    }

    private String passwd(String content) throws IOException {
        File file = folder.newFile();
        write(file, content);
        return file.getPath();
    }

    private String script(String body) throws IOException {
        File file = folder.newFile();
        write(file, "#!/bin/sh\n" + body + "\n");
        assumeTrue("needs executable scripts", file.setExecutable(true));
        return file.getPath();
    }

    private static void write(File file, String content) throws IOException {
        try (Writer writer = new OutputStreamWriter(
                new FileOutputStream(file), Charset.forName("ASCII"))) {
            writer.write(content);
        }
    }

    private static String run(String... command) {
        try {
            Process process = new ProcessBuilder(command).start();
            java.io.BufferedReader reader = new java.io.BufferedReader(
                    new java.io.InputStreamReader(process.getInputStream(),
                            Charset.forName("ASCII")));
            String line = reader.readLine();
            reader.close();
            return process.waitFor() == 0 && line != null ? line.trim() : null;
        } catch (IOException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    private void set(String name, Object value) throws Exception {
        Field field = UserIdMojo.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(mojo, value);
    }
}
