package com.tutornet.identity.adapter.out.mail;

import com.tutornet.identity.application.port.out.IdentityMailTransport;
import com.tutornet.identity.application.usecase.AuthFailure;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

public final class SmtpIdentityMail implements IdentityMailTransport {
    private final JavaMailSender sender;
    private final String from, verifyUrl, resetUrl;

    public SmtpIdentityMail(JavaMailSender sender, String from, String verifyUrl, String resetUrl) {
        this.sender = sender;
        this.from = from;
        this.verifyUrl = verifyUrl;
        this.resetUrl = resetUrl;
    }

    @Override
    public void send(String email, String purpose, String token) {
        boolean verify = purpose.equals("VERIFY_EMAIL")
                || purpose.equals("CHANGE_EMAIL")
                || purpose.equals("COMPLETE_REGISTRATION");
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        message.setSubject(verify ? "TutorNET: verify your email" : "TutorNET: reset your password");
        if (purpose.equals("CHANGE_EMAIL")) message.setSubject("TutorNET: confirm email change");
        // Fragment avoids putting the secret in HTTP server query/access logs. The UI must POST it.
        message.setText((verify ? verifyUrl : resetUrl) + "#token=" + token
                + (purpose.equals("CHANGE_EMAIL") ? "&purpose=CHANGE_EMAIL" : "")
                + "\nIf you did not request this, ignore this email.");
        if (purpose.equals("COMPLETE_REGISTRATION")) {
            message.setSubject("TutorNET: finish registration");
            message.setText(verifyUrl + "#token=" + token
                    + "\nChoose your own password to finish registration. Opening this link alone does not activate an account."
                    + "\nIf you did not request this, ignore this email.");
        } else if (purpose.equals("ACCOUNT_EXISTS")) {
            message.setSubject("TutorNET: registration request");
            message.setText(
                    "An account already exists or cannot be registered with this email. Sign in using your existing method,"
                            + " or request password recovery at " + resetUrl
                            + ".\nIf you did not request this, ignore this email.");
        }
        try {
            sender.send(message);
        } catch (MailException e) {
            throw new AuthFailure(AuthFailure.Code.MAIL_UNAVAILABLE);
        }
    }
}
