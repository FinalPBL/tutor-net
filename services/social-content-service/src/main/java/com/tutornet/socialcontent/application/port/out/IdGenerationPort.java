package com.tutornet.socialcontent.application.port.out;

import java.util.UUID;

public interface IdGenerationPort {
    UUID nextId();
}
