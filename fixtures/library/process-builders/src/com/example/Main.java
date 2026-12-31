package com.example;

import java.io.File;
import java.io.IOException;
import java.lang.ProcessBuilder.Redirect;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/** Where a program gets its files and its environment from. */
public final class Main {
    private static ProcessBuilder shell(String script) {
        return new ProcessBuilder("sh", "-c", script);
    }

    private static ProcessBuilder shell(String script, Map<String, String> environment) {
        ProcessBuilder builder = new ProcessBuilder("/bin/sh", "-c", script + " | /usr/bin/grep -v -e PWD -e SHLVL -e _=");
        builder.environment().clear();
        builder.environment().putAll(environment);
        return builder;
    }

    private static String all(ProcessBuilder builder) throws Exception {
        Process process = builder.start();
        String out = new String(process.getInputStream().readAllBytes());
        String err = new String(process.getErrorStream().readAllBytes());
        return "[" + out.replace('\n', '|') + "] [" + err.replace('\n', '|') + "] " + process.waitFor();
    }

    private static void commands() throws Exception {
        List<String> words = new ArrayList<>(List.of("echo", "1"));
        ProcessBuilder builder = new ProcessBuilder(words);
        words.add("2");
        System.out.println(builder.command() + " " + (builder.command() == words) + " " + builder.directory() + " " + builder.redirectInput() + " " + builder.redirectErrorStream());
        System.out.println(all(builder));
        System.out.println(all(builder.command("echo", "z")) + " " + builder.command() + " " + words);
        System.out.println(all(builder.command(words)));
    }

    private static void redirects(Path directory) throws Exception {
        for (Redirect redirect : new Redirect[] {Redirect.PIPE, Redirect.INHERIT, Redirect.DISCARD, Redirect.from(new File("x")), Redirect.to(new File("x")), Redirect.appendTo(new File("x"))}) {
            System.out.println(redirect + " " + redirect.type() + " " + redirect.file() + " " + redirect.equals(Redirect.to(new File("x"))) + " " + redirect.equals(Redirect.PIPE) + " " + (redirect.file() == null ? 0 : redirect.hashCode()));
        }
        System.out.println(Redirect.DISCARD.equals(Redirect.to(new File("/dev/null"))) + " " + List.of(Redirect.Type.values()));
        File in = directory.resolve("in").toFile(), out = directory.resolve("out").toFile();
        Files.writeString(in.toPath(), "from a file\n");
        Files.writeString(out.toPath(), "a longer text that is there before\n");
        System.out.println(all(shell("cat; echo e >&2").redirectInput(in).redirectOutput(out).redirectError(Redirect.appendTo(out))));
        System.out.println(all(shell("echo more").redirectOutput(Redirect.appendTo(out))));
        System.out.print(Files.readString(out.toPath()));
        System.out.println(all(shell("echo a; echo e >&2").redirectOutput(Redirect.DISCARD).redirectError(Redirect.DISCARD)));
        // With both in one stream, the file for errors stays empty.
        File errors = directory.resolve("errors").toFile();
        System.out.println(all(shell("echo a; echo e >&2").redirectErrorStream(true).redirectError(errors)) + " " + errors.length());
        ProcessBuilder same = shell("cat; echo to the same; echo and this >&2");
        System.out.flush();
        System.out.println(all(same.inheritIO()) + " " + same.redirectInput() + same.redirectOutput() + same.redirectError());
        System.out.println(ProcessBuilder.startPipeline(List.of(shell("cat").redirectInput(in), shell("cat").redirectOutput(out))).get(1).waitFor() + " " + Files.readString(out.toPath()).trim());
    }

    private static void environment() throws Exception {
        ProcessBuilder builder = new ProcessBuilder("/usr/bin/env");
        Map<String, String> environment = builder.environment();
        System.out.println(environment.equals(System.getenv()) + " " + environment.toString().equals(System.getenv().toString()) + " " + (environment == builder.environment()));
        environment.clear();
        for (String name : "one two three four five six seven eight nine ten eleven twelve".split(" ")) environment.put(name, name + "=é");
        // The order comes from the size of the environment that was there.
        System.out.println(all(shell("/usr/bin/env | /usr/bin/sort", environment)));
        System.out.println(new TreeMap<>(environment) + " " + environment.size() + " " + new TreeSet<>(environment.keySet()) + " " + new TreeSet<>(environment.values()));
        // Here it does not.
        String[] few = {"one=1", "two=2", "three=3", "four=4", "five=5", "six=6", "seven=7", "=eight=8", "PATH=9"};
        System.out.println(new String(Runtime.getRuntime().exec("/usr/bin/env", few).getInputStream().readAllBytes()).replace('\n', ' '));
        System.out.println(environment.remove("one") + " " + environment.remove("one") + " " + environment.get("two") + " " + environment.containsKey("two") + " " + environment.containsValue("six=é"));
        int changed = 0;
        for (Iterator<Map.Entry<String, String>> each = environment.entrySet().iterator(); each.hasNext();) {
            Map.Entry<String, String> entry = each.next();
            if (entry.getKey().length() > 3) each.remove();
            else if (entry.setValue(entry.getKey()).equals(entry.getKey() + "=é") && environment.entrySet().contains(entry)) changed++;
        }
        System.out.println(changed + " " + all(shell("/usr/bin/env | /usr/bin/sort", environment)) + " " + environment.equals(Map.of("two", "two", "six", "six", "ten", "ten")) + " " + (environment.hashCode() == Map.copyOf(environment).hashCode()));
        System.out.println(environment.keySet().remove("two") + " " + environment.keySet().removeAll(List.of("six", "none")) + " " + environment);
        environment.put("PATH", "/nowhere");
        // It is found with the variable of this program, but looks with its own.
        System.out.println(all(shell("/bin/echo $0 $PATH")).length() > 0);
        ProcessBuilder other = shell("/bin/echo $PATH");
        other.environment().put("PATH", "/nowhere");
        System.out.println(all(other));
    }

    private static void scripts(Path directory) throws Exception {
        File script = directory.resolve("script").toFile();
        Files.writeString(script.toPath(), "echo $0 $1\n");
        try {
            new ProcessBuilder("./script").directory(directory.toFile()).start();
        } catch (IOException e) {
            System.out.println(e.getCause().getMessage());
        }
        System.out.println(script.setExecutable(true));
        // It does not say which program it is for, and the name is one in the other directory.
        System.out.println(all(new ProcessBuilder("./script", "x").directory(directory.toFile())));
    }

    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("zjar-builders");
        commands();
        redirects(directory);
        environment();
        scripts(directory);
        for (File file : directory.toFile().listFiles()) file.delete();
        System.out.println(directory.toFile().delete());
    }
}
