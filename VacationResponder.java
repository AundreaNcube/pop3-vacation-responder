import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ExecutorCompletionService;
import java.util.logging.*;

public class VacationResponder
{

    private static final String TRIGGER_SUBJECT = "prac7";
    private static final String REPLIED_FILE = "replied_to.txt";
    private static final Logger LOG = Logger.getLogger(VacationResponder.class.getName());

    private final String pop3Host;
    private final int pop3Port;
    private final String pop3User;
    private final String pop3Pass;
    private final String smtpHost;
    private final int smtpPort;
    private final String myEmail;
    private final String vacationMessage;
    private final int pollSeconds;

    private final Set<String> repliedTo = new HashSet<>();

    public VacationResponder(Properties cfg) throws IOException {
        pop3Host = require(cfg, "pop3.host");
        pop3Port = Integer.parseInt(cfg.getProperty("pop3.port", "110"));
        pop3User = require(cfg, "pop3.username");
        pop3Pass = require(cfg, "pop3.password");
        smtpHost = require(cfg, "smtp.host");
        smtpPort = Integer.parseInt(cfg.getProperty("smtp.port", "25"));
        myEmail = require(cfg, "my.email");
        pollSeconds = Integer.parseInt(cfg.getProperty("poll.interval.seconds", "60"));
        vacationMessage = cfg.getProperty("vacation.message",
                "Thank you for your email. I am currently on vacation and will respond to your message when I return.");
        loadRepliedAddresses();

    }

    private static String require(Properties p, String k) {
        String v = p.getProperty(k, "").trim();
        if (v.isEmpty()) {
            throw new IllegalArgumentException("Missing config key: " + k);
        }
        return v;
    }

    public void runForever() {
        LOG.info("Vacation responder started. Poll interval: " + pollSeconds + " seconds.");
        LOG.info("Will only reply to messages with subject: " + TRIGGER_SUBJECT);

        while (!Thread.currentThread().isInterrupted()) {
            try {
                checkMailbox();
            } catch (Exception e) {
                LOG.warning("Mailbox check error: " + e.getMessage());
            }
            try {
                Thread.sleep(pollSeconds * 1000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public void checkMailbox() throws IOException {
        LOG.info("=== Checking mailbox on " + pop3Host + ":" + pop3Port + " ===");
        POP3Client pop3 = new POP3Client();
        try {
            pop3.connect(pop3Host, pop3Port);
            pop3.authenticate(pop3User, pop3Pass);

            int[] stat = pop3.stat();
            int count = stat[0];
            LOG.info("Mailbox contains " + count + " messages. " + stat[1] + " octets total.");

            if (count == 0) {
                return;
            }
            Map<Integer, Integer> sizes = pop3.list();
            for (int n = 1; n <= count; n++) {
                processMessage(pop3, n, sizes.getOrDefault(n, 0));
            }
        } finally {
            pop3.disconnect();
            LOG.info("Session closed - no messages deleted. ");
        }
    }

    private void processMessage(POP3Client pop3, int msgNum, int size) {
        try {
            String r = pop3.top(msgNum, 0);
            EmailMessage msg = EmailMessage.parse(r, msgNum, size);

            String replyAddr = EmailMessage.extractAddress(msg.getEffectiveReplyAddress());
            LOG.info("Message Number: " + msgNum + ": From: " + replyAddr + " 'Subject=' " + msg.getSubject() + " ");

            if (!msg.hasPrac7Subject()) {
                LOG.info(" Skip: subject is not '" + TRIGGER_SUBJECT + "'.");
            }

            if (msg.isFromMailingList()) {
                LOG.info("    SKIP: message appears to be from a mailing list.");
                return;
            }

            if (replyAddr.isEmpty() || !replyAddr.contains("@")) {
                LOG.warning("    SKIP: could not determine a valid reply address.");
                return;
            }

            if (replyAddr.equalsIgnoreCase(myEmail)) {
                LOG.info("    SKIP: message is from our own address.");
                return;
            }

            String key = replyAddr.toLowerCase();
            if (repliedTo.contains(key)) {
                LOG.info("    SKIP: already replied to " + replyAddr);
                return;
            }

            LOG.info("    SEND: sending vacation reply to " + replyAddr);
            sendReply(replyAddr, msg.getSubject());

            repliedTo.add(key);
            saveRepliedAddress(key);
            LOG.info("    DONE: reply sent and address recorded.");

        } catch (IOException e) {
            LOG.warning("    ERROR processing message #" + msgNum + ": " + e.getMessage());
        }

    }

    private void sendReply(String toAddress, String origSubject) throws IOException {
        SMTPClient smtp = new SMTPClient();

        try {
            smtp.connect(smtpHost, smtpPort);
            smtp.sendReply(myEmail, toAddress, "Re: " + origSubject, vacationMessage);
        } finally {
            smtp.disconnect();
        }
    }

    private void loadRepliedAddresses() throws IOException {
        Path path = Paths.get(REPLIED_FILE);
        if (!Files.exists(path)) {
            LOG.info("No existing replied addresses file found. Starting with empty reply history.");
            return;
        }
        repliedTo.addAll(Files.readAllLines(path));
        LOG.info("Loaded " + repliedTo.size() + " previously replied addresses from " + REPLIED_FILE);
    }

    private void saveRepliedAddress(String address) throws IOException {
        try (BufferedWriter bw = Files.newBufferedWriter(Paths.get(REPLIED_FILE),
                StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
            bw.write(address);
            bw.newLine();
        }
    }

    public void clearHistory() throws IOException {
        repliedTo.clear();
        Files.deleteIfExists(Paths.get(REPLIED_FILE));
        LOG.info("Reply history cleared.");
    }

    public Set<String> getRepliedAddresses() {
        return Collections.unmodifiableSet(repliedTo);
    }

}