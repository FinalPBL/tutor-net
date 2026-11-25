package com.tutornet.socialcontent.adapter.out.security;

import com.tutornet.socialcontent.application.port.out.ActorContextPort;
import com.tutornet.socialcontent.platform.security.CurrentActorProvider;
import org.springframework.stereotype.Component;

@Component
public class PlatformActorContextAdapter implements ActorContextPort {
    private final CurrentActorProvider actors;

    public PlatformActorContextAdapter(CurrentActorProvider actors) {
        this.actors = actors;
    }

    @Override
    public Actor current() {
        var actor = actors.current();
        return new Actor(actor.id(), actor.authorities(), actor.authenticated());
    }
}
