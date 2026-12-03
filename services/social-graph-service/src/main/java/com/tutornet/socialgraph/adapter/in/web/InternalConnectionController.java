package com.tutornet.socialgraph.adapter.in.web;

import com.tutornet.socialgraph.application.port.in.FollowServicePort;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/api/v1/connections")
public class InternalConnectionController {
    private final FollowServicePort follows;

    public InternalConnectionController(FollowServicePort follows) {
        this.follows = follows;
    }

    @GetMapping("/{userAId}/{userBId}")
    public ConnectionResponse check(@PathVariable UUID userAId, @PathVariable UUID userBId) {
        return new ConnectionResponse(follows.isConnected(userAId, userBId));
    }

    public record ConnectionResponse(boolean connected) {}
}
