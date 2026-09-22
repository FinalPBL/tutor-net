package com.tutornet.profile.adapter.in.web;

import com.tutornet.profile.application.port.in.FileAccessPort;
import java.util.UUID;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

@Component
public class FileAccessPolicy {
    private final AccessPolicy policy;
    private final FileAccessPort files;

    public FileAccessPolicy(AccessPolicy policy, FileAccessPort files) {
        this.policy = policy;
        this.files = files;
    }

    public void view(Jwt jwt, UUID target, boolean certificate) {
        files.view(jwt == null ? null : policy.user(jwt), target, certificate);
    }
}
