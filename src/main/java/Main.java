import java.io.File;
import java.util.*;

public class Main {
    public static void main(String[] args) throws Exception {
        // TODO: Uncomment the code below to pass the first stage
        while (true) {
            System.out.print("$ ");
            Scanner sc = new Scanner(System.in);
            String input = sc.nextLine();
            if (input.equals("exit")) {
                System.out.println("exit");
                break;
            }
            else if(input.startsWith("echo ")){
                System.out.println(input.substring(5));
            }
            else if(input.startsWith("type ")){
                String command = input.substring(5);
                if(command.equals("echo") || command.equals("exit") || command.equals("type")){
                    System.out.println(command + " is a shell builtin");
                }else{
                    String path = System.getenv("PATH");
                    String dirs[] = path.split(File.pathSeparator);
                    boolean found = false;

                    for(String dir : dirs){
                        File file = new File(dir, command);
                        if(file.exists() && file.canExecute()){
                            System.out.println(command + " is " + file.getAbsolutePath());
                            found = true;
                            break;
                        }
                    }
                    if(!found){
                        System.out.println(command + ": not found");
                    }
                }
            }
            else{
                System.out.println(input + ": command not found");
            }
        }
    }
}
