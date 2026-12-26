package util;

import java.util.Properties;
import javax.mail.Authenticator;
import javax.mail.Message;
import javax.mail.MessagingException;
import javax.mail.PasswordAuthentication;
import javax.mail.Session;
import javax.mail.Transport;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;
import service.ServiceException;

// Sends email through Gmail (prints it instead when mail.enabled=false)
public final class EmailUtil {
    private EmailUtil() { }

    public static void send(String toEmail, String subject, String body) {
        if (!Config.getBoolean("mail.enabled", false)) {
            System.out.println("========== [EMAIL - dev mode, not sent] ==========");
            System.out.println("To: " + toEmail);
            System.out.println("Subject: " + subject);
            System.out.println(body);
            System.out.println("==================================================");
            return;
        }

        String from = Config.get("mail.from", null);
        String password = Config.get("mail.appPassword", null);
        if (from == null || password == null) {
            throw new ServiceException("Email is enabled but mail.from / mail.appPassword are missing in config.properties.");
        }

        Properties props = new Properties();
        props.put("mail.smtp.host", Config.get("mail.smtp.host", "smtp.gmail.com"));
        props.put("mail.smtp.port", Config.get("mail.smtp.port", "587"));
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", "true");

        Session session = Session.getInstance(props, new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(from, password);
            }
        });

        try {
            Message message = new MimeMessage(session);
            message.setFrom(new InternetAddress(from));
            message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(toEmail));
            message.setSubject(subject);
            message.setText(body);
            Transport.send(message);
        } catch (MessagingException e) {
            throw new ServiceException("Could not send the email: " + e.getMessage(), e);
        }
    }
}
