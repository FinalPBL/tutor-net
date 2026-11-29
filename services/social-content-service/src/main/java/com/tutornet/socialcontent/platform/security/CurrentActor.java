package com.tutornet.socialcontent.platform.security;

import java.util.Set;

public record CurrentActor(String id, Set<String> authorities, boolean authenticated) {}
