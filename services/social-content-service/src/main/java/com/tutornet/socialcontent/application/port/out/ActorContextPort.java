package com.tutornet.socialcontent.application.port.out;

import java.util.Set;

public interface ActorContextPort {
    Actor current();

    record Actor(String id, Set<String> authorities, boolean authenticated) {}
}
