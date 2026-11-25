package com.tutornet.socialcontent.adapter.out.security;

import com.tutornet.socialcontent.application.port.out.IdGenerationPort;
import com.tutornet.socialcontent.platform.id.IdGenerator;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class PlatformIdGenerationAdapter implements IdGenerationPort {
    private final IdGenerator ids;

    public PlatformIdGenerationAdapter(IdGenerator ids) {
        this.ids = ids;
    }

    @Override
    public UUID nextId() {
        return ids.nextId();
    }
}
