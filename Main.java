import java.io.*;
import java.util.Properties;
import java.util.logging.*;

public class Main {
 
    public static void main(String[] args) {
        setupLogging();
 
        String configPath = (args.length > 0) ? args[0] : "config.properties";
        Logger log = Logger.getLogger(Main.class.getName());
 
        log.info("Prac7 Vacation Responder");
        log.info("Loading config from: " + configPath);
 
        Properties cfg = new Properties();
        try (InputStream in = new FileInputStream(configPath)) {
            cfg.load(in);
        } catch (IOException e) {
            System.err.println("ERROR: Cannot read config file '" + configPath + "': " + e.getMessage());
            System.err.println("Make sure config.properties exists and is filled in.");
            System.exit(1);
        }
 
        try {
            VacationResponder responder = new VacationResponder(cfg);
            responder.runForever();
        } catch (IllegalArgumentException e) {
            System.err.println("ERROR: Bad configuration — " + e.getMessage());
            System.exit(1);
        } catch (IOException e) {
            System.err.println("ERROR: " + e.getMessage());
            System.exit(2);
        }
    }

    private static void setupLogging() {
        Logger root = Logger.getLogger("");
        root.setLevel(Level.INFO);
        for (Handler h : root.getHandlers()) {
            h.setFormatter(new SimpleFormatter() {
                @Override
                public String format(LogRecord r) {
                    return String.format("[%tT] %s%n",
                        new java.util.Date(r.getMillis()), r.getMessage());
                }
            });
        }
    }
}