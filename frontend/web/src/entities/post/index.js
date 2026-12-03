export { getFeedPosts } from '@/entities/post/api/postApi'
export { FEED_ITEM_TYPES } from '@/entities/post/model/constants'

export { addSocialPost, getCreatedPosts, useCreatedPosts } from '@/entities/post/model/postStore'
export { usePostLiked, usePostSaved } from '@/entities/post/model/postInteractionStore'

// Social Content Service (real API).
export * as socialContentApi from '@/entities/post/api/socialContentApi'
export { SOCIAL_IMAGE_RULES, normalizeSocialPost, normalizeFeedPost, normalizeComment, socialAuthor, relativeTime } from '@/entities/post/model/socialContract'
export { socialKeys, bindSocialSession, patchSocialPost, removeSocialPost, setAuthorFollowed, isFeedUnavailable, useHomeFeed, showFeedIncoming, usePendingPosts, addPendingPost, dropPendingPosts, useSocialPosts, useSocialPostDetail, usePostImageUrl, useCreateSocialPost, useSetPostLike, useDeleteSocialPost, usePostComments, useCreateComment, useDeleteComment, useSetCommentLike } from '@/entities/post/model/socialQueries'
export { getSocialErrorMessage } from '@/entities/post/model/socialErrors'
