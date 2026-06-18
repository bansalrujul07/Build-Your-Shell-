import java.io.File;
import java.util.*;

public class Main {
    static class Job {
        int id;
        Process process;
        String command;
        String status;

        Job(int id, Process process, String command, String status) {
            this.id = id;
            this.process = process;
            this.command = command;
            this.status = status;
        }
    }

    public static void main(String[] args) throws Exception {
        // TODO: Uncomment the code below to pass the first stage
        Scanner sc = new Scanner(System.in);
        String currDir = System.getProperty("user.dir");
        List<Job> jobs = new ArrayList<>();
        while (true) {
            reapDoneJobs(jobs);
            System.out.print("$ ");
            String input = sc.nextLine();
            String originalInput = input;
            List<String> parts = parseCommand(input);
            String outputFile = null;
            String errorFile = null;
            String appendOutputFile = null;
            String appendErrorFile = null;

            int appendIndex = parts.indexOf(">>");

            if (appendIndex == -1) {
                appendIndex = parts.indexOf("1>>");
            }

            if (appendIndex != -1) {
                appendOutputFile = parts.get(appendIndex + 1);
                parts = new ArrayList<>(parts.subList(0, appendIndex));

                if (parts.isEmpty())
                    continue;
            }

            int redirectIndex = parts.indexOf(">");

            if (redirectIndex == -1) {
                redirectIndex = parts.indexOf("1>");
            }

            if (redirectIndex != -1) {
                outputFile = parts.get(redirectIndex + 1);
                parts = new ArrayList<>(parts.subList(0, redirectIndex));
            }

            int appendErrorIndex = parts.indexOf("2>>");

            if (appendErrorIndex != -1) {
                appendErrorFile = parts.get(appendErrorIndex + 1);
                parts = new ArrayList<>(parts.subList(0, appendErrorIndex));

                if (parts.isEmpty())
                    continue;
            }

            int errorIndex = parts.indexOf("2>");

            if (errorIndex != -1) {
                errorFile = parts.get(errorIndex + 1);
                parts = new ArrayList<>(parts.subList(0, errorIndex));
            }
            if (errorFile != null) {
                java.nio.file.Files.writeString(java.nio.file.Path.of(errorFile), "");
            }

            if (appendErrorFile != null) {
                java.nio.file.Files.writeString(
                        java.nio.file.Path.of(appendErrorFile),
                        "",
                        java.nio.file.StandardOpenOption.CREATE,
                        java.nio.file.StandardOpenOption.APPEND);
            }

            if (parts.isEmpty()) {
                continue;
            }
            boolean background = false;

            if (!parts.isEmpty() && parts.get(parts.size() - 1).equals("&")) {
                background = true;
                parts.remove(parts.size() - 1);
            }
            String command = parts.get(0);

            int pipeIndex = parts.indexOf("|");

            if (pipeIndex != -1) {
                List<String> leftParts = new ArrayList<>(parts.subList(0, pipeIndex));
                List<String> rightParts = new ArrayList<>(parts.subList(pipeIndex + 1, parts.size()));

                ProcessBuilder pb1 = new ProcessBuilder(leftParts);
                ProcessBuilder pb2 = new ProcessBuilder(rightParts);

                pb1.redirectError(ProcessBuilder.Redirect.INHERIT);
                pb2.redirectError(ProcessBuilder.Redirect.INHERIT);

                Process p1 = pb1.start();
                Process p2 = pb2.start();

                Thread pipeThread = new Thread(() -> {
                    try {
                        p1.getInputStream().transferTo(p2.getOutputStream());
                        p2.getOutputStream().close();
                    } catch (Exception e) {
                    }
                });

                pipeThread.start();

                p2.getInputStream().transferTo(System.out);

                p2.waitFor();
                p1.destroy();

                continue;
            }
            if (command.equals("exit")) {
                break;
            } else if (command.equals("echo")) {
                StringBuilder sb = new StringBuilder();

                for (int i = 1; i < parts.size(); i++) {
                    if (i > 1)
                        sb.append(" ");
                    sb.append(parts.get(i));
                }

                if (appendOutputFile != null) {
                    appendOutput(sb.toString(), appendOutputFile);
                } else {
                    writeOutput(sb.toString(), outputFile);
                }
            } else if (command.equals("pwd")) {
                System.out.println(currDir);
            } else if (command.equals("cd")) {
                String dir = input.substring(3);
                if (dir.equals("~")) {
                    dir = System.getenv("HOME");
                }
                File target;
                if (dir.startsWith("/")) {
                    target = new File(dir);
                } else {
                    target = new File(currDir, dir);
                }
                if (target.exists() && target.isDirectory()) {
                    currDir = target.getCanonicalPath();
                } else {
                    System.out.println("cd: " + dir + ": No such file or directory");
                }
            } else if (command.equals("type")) {
                String typeCommand = parts.get(1);
                if (isBuiltin(typeCommand)) {
                    System.out.println(typeCommand + " is a shell builtin");
                } else {
                    String path = findExecutable(typeCommand);

                    if (path != null) {
                        System.out.println(typeCommand + " is " + path);
                    } else {
                        System.out.println(typeCommand + ": not found");
                    }
                }
            } else if (command.equals("jobs")) {
                printJobsAndRemoveDone(jobs);
            } else {
                String path = findExecutable(command);

                if (path == null) {
                    System.out.println(command + ": command not found");
                } else {
                    List<String> commandWithArgs = new ArrayList<>();

                    commandWithArgs.add(command);

                    for (int i = 1; i < parts.size(); i++) {
                        commandWithArgs.add(parts.get(i));
                    }

                    ProcessBuilder pb = new ProcessBuilder(commandWithArgs);

                    if (outputFile != null) {
                        pb.redirectOutput(new File(outputFile));
                    } else if (appendOutputFile != null) {
                        pb.redirectOutput(ProcessBuilder.Redirect.appendTo(new File(appendOutputFile)));
                    } else {
                        pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                    }

                    if (errorFile != null) {
                        pb.redirectError(new File(errorFile));
                    } else if (appendErrorFile != null) {
                        pb.redirectError(ProcessBuilder.Redirect.appendTo(new File(appendErrorFile)));
                    } else {
                        pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                    }

                    Process process = pb.start();

                    if (background) {
                        int jobId = getNextJobId(jobs);

                        jobs.add(new Job(jobId, process, originalInput, "Running"));
                        System.out.println("[" + jobId + "] " + process.pid());
                    } else {
                        process.waitFor();
                    }
                }
            }
        }
    }

    private static boolean isBuiltin(String command) {
        return command.equals("echo")
                || command.equals("exit")
                || command.equals("type")
                || command.equals("pwd")
                || command.equals("cd")
                || command.equals("jobs");
    }

    private static String findExecutable(String command) {
        String path = System.getenv("PATH");

        if (path == null) {
            return null;
        }

        String[] dirs = path.split(File.pathSeparator);

        for (String dir : dirs) {
            File file = new File(dir, command);

            if (file.exists() && file.canExecute()) {
                return file.getAbsolutePath();
            }
        }

        return null;
    }

    private static void reapDoneJobs(List<Job> jobs) {
        int latestJobId = -1;
        int previousJobId = -1;

        for (Job job : jobs) {
            if (job.id > latestJobId) {
                previousJobId = latestJobId;
                latestJobId = job.id;
            } else if (job.id > previousJobId) {
                previousJobId = job.id;
            }
        }

        Iterator<Job> iterator = jobs.iterator();

        while (iterator.hasNext()) {
            Job job = iterator.next();

            if (!job.process.isAlive()) {
                String marker = " ";

                if (job.id == latestJobId) {
                    marker = "+";
                } else if (job.id == previousJobId) {
                    marker = "-";
                }

                String doneCommand = job.command;

                if (doneCommand.endsWith(" &")) {
                    doneCommand = doneCommand.substring(0, doneCommand.length() - 2);
                }

                System.out.printf("[%d]%s  %-24s%s%n", job.id, marker, "Done", doneCommand);

                iterator.remove();
            }
        }
    }

    private static void printJobsAndRemoveDone(List<Job> jobs) {
        int latestJobId = -1;
        int previousJobId = -1;

        for (Job job : jobs) {
            if (job.id > latestJobId) {
                previousJobId = latestJobId;
                latestJobId = job.id;
            } else if (job.id > previousJobId) {
                previousJobId = job.id;
            }
        }

        Iterator<Job> iterator = jobs.iterator();

        while (iterator.hasNext()) {
            Job job = iterator.next();

            String marker = " ";
            if (job.id == latestJobId) {
                marker = "+";
            } else if (job.id == previousJobId) {
                marker = "-";
            }

            if (job.process.isAlive()) {
                System.out.printf("[%d]%s  %-24s%s%n", job.id, marker, "Running", job.command);
            } else {
                String doneCommand = job.command;
                if (doneCommand.endsWith(" &")) {
                    doneCommand = doneCommand.substring(0, doneCommand.length() - 2);
                }

                System.out.printf("[%d]%s  %-24s%s%n", job.id, marker, "Done", doneCommand);
                iterator.remove();
            }
        }
    }

    private static int getNextJobId(List<Job> jobs) {
        int id = 1;

        while (true) {
            boolean used = false;

            for (Job job : jobs) {
                if (job.id == id) {
                    used = true;
                    break;
                }
            }

            if (!used) {
                return id;
            }

            id++;
        }
    }

    private static List<String> parseCommand(String input) {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inSingleQuotes = false;
        boolean inDoubleQuotes = false;
        // boolean escaped = false;

        for (int i = 0; i < input.length(); i++) {
            char ch = input.charAt(i);

            if (ch == '\'' && !inDoubleQuotes) {
                inSingleQuotes = !inSingleQuotes;
            } else if (ch == '"' && !inSingleQuotes) {
                inDoubleQuotes = !inDoubleQuotes;
            } else if (ch == '\\' && !inSingleQuotes) {
                if (inDoubleQuotes) {
                    if (i + 1 < input.length()) {
                        char next = input.charAt(i + 1);
                        if (next == '"' || next == '\\') {
                            current.append(next);
                            i++;
                        } else {
                            current.append(ch);
                        }
                    } else {
                        current.append(ch);
                    }
                } else {
                    if (i + 1 < input.length()) {
                        current.append(input.charAt(i + 1));
                        i++;
                    }
                }
            } else if (ch == ' ' && !inSingleQuotes && !inDoubleQuotes) {
                if (current.length() > 0) {
                    tokens.add(current.toString());
                    current.setLength(0);
                }
            } else {
                current.append(ch);
            }
        }
        if (current.length() > 0) {
            tokens.add(current.toString());
        }
        return tokens;
    }

    private static void writeOutput(String text, String outputFile) throws Exception {
        if (outputFile == null) {
            System.out.println(text);
        } else {
            java.nio.file.Files.writeString(
                    java.nio.file.Path.of(outputFile),
                    text + System.lineSeparator());
        }
    }

    private static void appendOutput(String text, String file) throws Exception {
        java.nio.file.Files.writeString(
                java.nio.file.Path.of(file),
                text + System.lineSeparator(),
                java.nio.file.StandardOpenOption.CREATE,
                java.nio.file.StandardOpenOption.APPEND);
    }
}
