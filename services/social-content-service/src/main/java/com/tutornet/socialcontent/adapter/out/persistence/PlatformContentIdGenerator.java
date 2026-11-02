package com.tutornet.socialcontent.adapter.out.persistence;

import com.tutornet.socialcontent.application.port.out.ContentIdGenerator;
import com.tutornet.socialcontent.platform.id.IdGenerator;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class PlatformContentIdGenerator implements ContentIdGenerator {
    private final IdGenerator ids;

    public PlatformContentIdGenerator(IdGenerator ids) {
        this.ids = ids;
    }

    @Override
    public UUID nextId() {
        return ids.nextId();
    }
}
