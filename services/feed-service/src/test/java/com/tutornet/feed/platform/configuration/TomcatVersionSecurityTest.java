package com.tutornet.feed.platform.configuration;

import static org.assertj.core.api.Assertions.assertThat;

import org.apache.catalina.util.ServerInfo;
import org.junit.jupiter.api.Test;

class TomcatVersionSecurityTest {
    @Test
    void embeddedTomcatIncludesSecurityConstraintBypassFix() {
        String[] versionParts = ServerInfo.getServerNumber().split("\\.");
        int major = Integer.parseInt(versionParts[0]);
        int minor = Integer.parseInt(versionParts[1]);
        int patch = Integer.parseInt(versionParts[2].replaceFirst("[^0-9].*$", ""));

        boolean includesCve202665182Fix = major > 11 || (major == 11 && (minor > 0 || (minor == 0 && patch >= 25)));

        assertThat(includesCve202665182Fix)
                .as("embedded Tomcat version %s must include the CVE-2026-65182 fix", ServerInfo.getServerNumber())
                .isTrue();
    }
}
