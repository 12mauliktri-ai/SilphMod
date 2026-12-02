package dev.silphmod.nativecheck;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Manual account switching, driven by pogoswitch's shell script. */
final class PogoAccounts {
    static final class Account {
        private static final int[] COLORS = {0xffe91e63, 0xff3f51b5, 0xff009688, 0xffff9800,
                0xff8e24aa, 0xff2196f3, 0xff4caf50, 0xfff44336};
        final String name;
        final long saved;
        final String note;
        final String version;
        final boolean current;

        Account(String name, long saved, String note, String version, boolean current) {
            this.name = name;
            this.saved = saved;
            this.note = note == null ? "" : note;
            this.version = version == null ? "" : version;
            this.current = current;
        }

        int color() {
            return COLORS[Math.abs(name.hashCode()) % COLORS.length];
        }

        String initial() {
            return name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.US);
        }

        String when() {
            if (saved <= 0) return "never saved";
            long days = (System.currentTimeMillis() / 1000L - saved) / 86400L;
            if (days <= 0) return "used today";
            if (days == 1) return "used 1 d ago";
            return "used " + days + " d ago";
        }
    }

    static final class Snapshot {
        final String script, store, open, pkg, mode;
        final List<Account> accounts;

        Snapshot(String script, String store, String open, String pkg, String mode,
                 List<Account> accounts) {
            this.script = script == null ? "" : script;
            this.store = store == null ? "" : store;
            this.open = open == null ? "" : open;
            this.pkg = pkg == null ? "" : pkg;
            this.mode = mode == null ? "" : mode;
            this.accounts = accounts;
        }

        boolean ready() {
            return !script.isEmpty();
        }

        String summary() {
            return "script: " + (script.isEmpty() ? "not found" : script)
                    + "\naccounts: " + (store.isEmpty() ? "not found" : store)
                    + "\npackage: " + (pkg.isEmpty() ? "not found" : pkg);
        }
    }

    private PogoAccounts() {
    }

    private static String mode;

    private static final String PROBE =
            "DEF=com.nianticlabs.pokemongo; " +
            "P=''; for c in $(pm list packages 2>/dev/null | sed 's/package://' | grep -i pokemongo); " +
            "do [ -d \"/data/data/$c\" ] && P=\"$c\" && break; done; " +
            "[ -z \"$P\" ] && P=$DEF; " +
            "SUF=''; [ \"$P\" != \"$DEF\" ] && SUF=\"_$P\"; " +
            "D=\"/data/local/pogo_accounts$SUF\"; " +
            "if [ ! -d \"$D\" ] || [ -z \"$(ls -1 \"$D\" 2>/dev/null)\" ]; " +
            "then P=$DEF; SUF=''; D=/data/local/pogo_accounts; fi; " +
            "echo \"PKG=$P\"; " +
            "S=''; for c in /data/local/pogo.sh /data/local/bin/pogo.sh " +
            "/data/adb/service.d/pogo.sh /sdcard/pogo.sh; do [ -f \"$c\" ] && S=\"$c\" && break; done; " +
            "[ -z \"$S\" ] && S=$(ls -d /data/local/*pogo*.sh 2>/dev/null | head -1); " +
            "[ -d \"$D\" ] || D=$(ls -d /data/local/pogo_accounts* 2>/dev/null | head -1); " +
            "M=/data/local/pogo_meta; " +
            "case \"$D\" in /data/local/pogo_accounts*) M=\"/data/local/pogo_meta${D#/data/local/pogo_accounts}\";; esac; " +
            "echo \"SCRIPT=$S\"; echo \"STORE=$D\"; " +
            "echo \"CUR=$(cat /data/local/pogo_current${D#/data/local/pogo_accounts} 2>/dev/null)\"; " +
            "for n in $(ls -1 \"$D\" 2>/dev/null); do echo \"ACC=$n\"; " +
            "echo \"T=$(cat \"$M/$n.time\" 2>/dev/null)\"; " +
            "echo \"V=$(cat \"$M/$n.ver\" 2>/dev/null)\"; " +
            "echo \"N=$(cat \"$M/$n.note\" 2>/dev/null)\"; done";

    private static String exec(String[] argv) {
        StringBuilder text = new StringBuilder();
        try {
            Process process = new ProcessBuilder(argv).redirectErrorStream(true).start();
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            String line;
            while ((line = reader.readLine()) != null) text.append(line).append('\n');
            process.waitFor();
        } catch (Exception error) {
            text.append("error: ").append(error.toString());
        }
        return text.toString().trim();
    }

    static String run(String command) {
        if (mode == null) {
            String master = exec(new String[]{"su", "--mount-master", "-c",
                    "ls -d /data/data/com.nianticlabs.pokemongo 2>/dev/null"});
            mode = master.contains("pokemongo") ? "master" : "plain";
            if (!mode.equals("master")) {
                String probe = exec(new String[]{"su", "--mount-master", "-c",
                        "pm list packages 2>/dev/null | grep -i pokemongo | head -1"});
                if (probe.contains("pokemongo")) mode = "master";
            }
        }
        if (mode.equals("master"))
            return exec(new String[]{"su", "--mount-master", "-c", command});
        return exec(new String[]{"su", "-c", command});
    }

    static Snapshot snapshot() {
        String script = "";
        String store = "";
        String open = "";
        String pkg = "";
        List<Account> accounts = new ArrayList<>();
        String current = null;
        long time = 0;
        String version = "";
        String note = "";
        for (String raw : run(PROBE).split("\n")) {
            String line = raw.trim();
            if (line.startsWith("PKG=")) {
                pkg = line.substring(4).trim();
            } else if (line.startsWith("SCRIPT=")) {
                script = line.substring(7).trim();
            } else if (line.startsWith("STORE=")) {
                store = line.substring(6).trim();
            } else if (line.startsWith("CUR=")) {
                open = line.substring(4).trim();
            } else if (line.startsWith("ACC=")) {
                if (current != null)
                    accounts.add(new Account(current, time, note, version, current.equals(open)));
                current = line.substring(4).trim();
                time = 0;
                version = "";
                note = "";
            } else if (line.startsWith("T=")) {
                time = number(line.substring(2));
            } else if (line.startsWith("V=")) {
                version = line.substring(2).trim();
            } else if (line.startsWith("N=")) {
                note = line.substring(2).trim();
            }
        }
        if (current != null)
            accounts.add(new Account(current, time, note, version, current.equals(open)));
        return new Snapshot(script, store, open, pkg, mode == null ? "" : mode, accounts);
    }

    static String call(String pkg, String script, String... args) {
        StringBuilder command = new StringBuilder("PKG=");
        command.append(quote(pkg.isEmpty() ? "com.nianticlabs.pokemongo" : pkg));
        command.append(" sh ").append(script.isEmpty() ? "/data/local/pogo.sh" : script);
        for (String arg : args) command.append(' ').append(quote(arg));
        return run(command.toString());
    }

    private static String quote(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }

    private static long number(String text) {
        try {
            return Long.parseLong(text.trim());
        } catch (Exception ignored) {
            return 0;
        }
    }
}
