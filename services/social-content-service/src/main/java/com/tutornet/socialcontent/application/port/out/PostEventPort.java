package com.tutornet.socialcontent.application.port.out;

import com.tutornet.socialcontent.domain.SocialContent.Post;

public interface PostEventPort {
    void postCreated(Post post);

    void postUpdated(Post post);

    void postModerated(Post post);

    void postDeleted(Post post);

    void postEngagementUpdated(Post post);
}
