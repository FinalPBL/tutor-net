package com.tutornet.identity.adapter.in.web.auth;

import com.tutornet.identity.application.port.in.AuthOperations;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@ConditionalOnProperty(name = "identity.auth.enabled", havingValue = "true")
public class AuthenticationController {
    private final AuthOperations auth;

    public AuthenticationController(AuthOperations auth) {
        this.auth = auth;
    }

    // Chỉ nhận email; chủ hộp thư đặt mật khẩu ở bước hoàn tất.
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void register(@Valid @RequestBody Email r) {
        auth.register(r.email());
    }

    @PostMapping("/registrations/complete")
    public AuthOperations.Registration completeRegistration(@Valid @RequestBody Reset r) {
        return auth.completeRegistration(r.token(), r.password());
    }

    // Đăng nhập và cấp cặp access/refresh token.
    @PostMapping("/login")
    public AuthOperations.Tokens login(@Valid @RequestBody Credentials r) {
        return auth.login(r.email(), r.password());
    }

    // Đổi refresh token hợp lệ lấy cặp token mới.
    @PostMapping({"/refresh", "/token/refresh"})
    public AuthOperations.Tokens refresh(@Valid @RequestBody Refresh r) {
        return auth.refresh(r.refreshToken());
    }

    // Đăng xuất bằng cách thu hồi session family của refresh token.
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody Refresh r) {
        auth.logout(r.refreshToken());
    }

    // Yêu cầu gửi lại email xác minh tài khoản.
    @PostMapping({"/verification/request", "/email-verifications/resend"})
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void requestVerification(@Valid @RequestBody Email r) {
        auth.requestVerification(r.email());
    }

    // Xác minh email bằng token dùng một lần.
    @PostMapping({"/verification/confirm", "/email-verifications/confirm"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verify(@Valid @RequestBody Token r) {
        auth.verify(r.token());
    }

    // Yêu cầu gửi email đặt lại mật khẩu.
    @PostMapping({"/password/reset/request", "/password-reset-requests"})
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void requestReset(@Valid @RequestBody Email r) {
        auth.requestReset(r.email());
    }

    // Đặt mật khẩu mới bằng reset token hợp lệ.
    @PostMapping({"/password/reset/confirm", "/password-resets/confirm"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(@Valid @RequestBody Reset r) {
        auth.reset(r.token(), r.password());
    }

    // Trả thông tin cơ bản của người dùng đang đăng nhập.
    @GetMapping("/me")
    public AuthOperations.UserView me(@AuthenticationPrincipal Jwt jwt) {
        return auth.me(UUID.fromString(jwt.getSubject()));
    }

    // Dữ liệu email và mật khẩu dùng cho đăng ký hoặc đăng nhập.
    public record Credentials(
            @NotBlank @Size(max = 320) String email,
            @NotBlank @Size(max = 256) String password) {
        @Override
        public String toString() {
            return "Credentials[REDACTED]";
        }
    }

    // Dữ liệu email dùng khi yêu cầu gửi thư xác minh hoặc reset.
    public record Email(@NotBlank @Size(max = 320) String email) {
        @Override
        public String toString() {
            return "Email[REDACTED]";
        }
    }

    // Dữ liệu refresh token dùng để làm mới token hoặc đăng xuất.
    public record Refresh(
            @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String refreshToken) {
        @Override
        public String toString() {
            return "Refresh[REDACTED]";
        }
    }

    // Dữ liệu action token dùng để xác minh email.
    public record Token(
            @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String token) {
        @Override
        public String toString() {
            return "Token[REDACTED]";
        }
    }

    // Dữ liệu reset token và mật khẩu mới.
    public record Reset(
            @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String token,
            @NotBlank @Size(max = 256) String password) {
        @Override
        public String toString() {
            return "Reset[REDACTED]";
        }
    }
}
