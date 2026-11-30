export { getFeedPosts } from '@/entities/post/api/postApi'
export { FEED_ITEM_TYPES } from '@/entities/post/model/constants'

export { addSocialPost, getCreatedPosts, useCreatedPosts } from '@/entities/post/model/postStore'
export { usePostLiked, usePostSaved } from '@/entities/post/model/postInteractionStore'

// Social Content Service (real API).
export * as socialContentApi from '@/entities/post/api/socialContentApi'
export { SOCIAL_IMAGE_RULES, normalizeSocialPost, normalizeComment, socialAuthor } from '@/entities/post/model/socialContract'
export { socialKeys, bindSocialSession, useSocialPosts, usePublicAuthorName, usePostImageUrl, useCreateSocialPost, useSetPostLike, useDeleteSocialPost, usePostComments, useCreateComment, useDeleteComment } from '@/entities/post/model/socialQueries'
export { getSocialErrorMessage } from '@/entities/post/model/socialErrors'
