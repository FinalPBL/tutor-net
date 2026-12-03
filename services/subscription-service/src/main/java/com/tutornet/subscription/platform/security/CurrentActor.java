package com.tutornet.subscription.platform.security;

import java.util.Set;

public record CurrentActor(String id, Set<String> authorities, boolean authenticated) {}
