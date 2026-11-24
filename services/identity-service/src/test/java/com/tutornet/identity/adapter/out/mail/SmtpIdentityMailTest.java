package com.tutornet.identity.adapter.out.mail;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.tutornet.identity.application.usecase.AuthFailure;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.mail.*;
import org.springframework.mail.javamail.*;

class SmtpIdentityMailTest {
    @Test
    void registrationMailRequiresOwnerChosenPasswordAndExistingAccountMailHasNoToken() {
        var sender = mock(JavaMailSender.class);
        var mail = new SmtpIdentityMail(
                sender, "identity@example.test", "https://app.example.test/verify", "https://app.example.test/reset");
        mail.send("user@example.test", "COMPLETE_REGISTRATION", "registration-secret");
        mail.send("user@example.test", "ACCOUNT_EXISTS", "must-not-appear");
        var capture = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender, times(2)).send(capture.capture());
        assertThat(capture.getAllValues().get(0).getText())
                .contains("#token=registration-secret", "Choose your own password");
        assertThat(capture.getAllValues().get(1).getText())
                .contains("Sign in", "password recovery")
                .doesNotContain("#token=", "must-not-appear");
    }

    @Test
    void deliversVerificationAndResetThroughRealLocalSmtpTransport() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 2, InetAddress.getLoopbackAddress());
                var executor = Executors.newSingleThreadExecutor()) {
            server.setSoTimeout(10000);
            Future<String> received = executor.submit(() -> {
                StringBuilder body = new StringBuilder();
                for (int message = 0; message < 2; message++) {
                    try (Socket socket = server.accept();
                            var in = new BufferedReader(
                                    new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
                            var out = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.US_ASCII)) {
                        socket.setSoTimeout(10000);
                        out.print("220 localhost test SMTP\r\n");
                        out.flush();
                        boolean data = false;
                        String line;
                        while ((line = in.readLine()) != null) {
                            if (data) {
                                if (line.equals(".")) {
                                    data = false;
                                    out.print("250 accepted\r\n");
                                } else body.append(line).append('\n');
                            } else if (line.startsWith("DATA")) {
                                data = true;
                                out.print("354 send data\r\n");
                            } else if (line.startsWith("QUIT")) {
                                out.print("221 bye\r\n");
                                out.flush();
                                break;
                            } else out.print("250 OK\r\n");
                            out.flush();
                        }
                    }
                }
                return body.toString();
            });
            JavaMailSenderImpl sender = new JavaMailSenderImpl();
            sender.setHost("localhost");
            sender.setPort(server.getLocalPort());
            sender.getJavaMailProperties().put("mail.smtp.timeout", "5000");
            var mail = new SmtpIdentityMail(
                    sender,
                    "identity@example.test",
                    "https://app.example.test/verify",
                    "https://app.example.test/reset");
            mail.send("user@example.test", "VERIFY_EMAIL", "verification-secret");
            mail.send("user@example.test", "RESET_PASSWORD", "reset-secret");
            assertThat(received.get(10, TimeUnit.SECONDS))
                    .contains(
                            "To: user@example.test",
                            "https://app.example.test/verify#token=verification-secret",
                            "https://app.example.test/reset#token=reset-secret");
        }
    }

    @Test
    void emailChangeLinkIdentifiesTheAuthenticatedConfirmationFlow() {
        var sender = mock(JavaMailSender.class);
        var mail = new SmtpIdentityMail(
                sender, "identity@example.test", "https://app.example.test/verify", "https://app.example.test/reset");
        mail.send("user@example.test", "CHANGE_EMAIL", "change-secret");
        var message = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(message.capture());
        assertThat(message.getValue().getText())
                .contains("https://app.example.test/verify#token=change-secret&purpose=CHANGE_EMAIL");
    }

    @Test
    void transportFailureDoesNotLeakSmtpCredentialsOrRecipient() {
        var sender = mock(JavaMailSender.class);
        doThrow(new MailSendException("sensitive transport details"))
                .when(sender)
                .send(any(SimpleMailMessage.class));
        var mail = new SmtpIdentityMail(
                sender, "identity@example.test", "https://app.example.test/verify", "https://app.example.test/reset");
        assertThatThrownBy(() -> mail.send("user@example.test", "VERIFY_EMAIL", "secret"))
                .isInstanceOf(AuthFailure.class)
                .hasMessage("MAIL_UNAVAILABLE")
                .hasNoCause();
    }
}
