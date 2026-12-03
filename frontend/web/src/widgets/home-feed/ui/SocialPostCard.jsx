import { useState } from 'react'
import { Link } from 'react-router-dom'
import { profilePathFor, useAvatarImage, useMyProfile, usePersonAvatar, usePersonCard, useSessionUserId } from '@/entities/profile'
import {
  getSocialErrorMessage, relativeTime, socialAuthor, useCreateComment, useDeleteComment, useDeleteSocialPost, usePostComments, usePostImageUrl,
  usePostSaved, useSetCommentLike, useSetPostLike, useSocialPostDetail,
} from '@/entities/post'
import { ROUTES } from '@/shared/config'
import { POST_HEADER_TOKENS } from '@/shared/ui/cardHeaderTokens'
import { Avatar, Card, ConfirmDialog, HOME_STYLES, OverflowMenu, PillButton, PostActionBar, PostHeader, TextAreaField, ThumbUpIcon } from '@/shared/ui'
import { TextBody } from '@/widgets/home-feed/ui/TextBody'
import { PostPhoto } from './PostPhoto'

// FE rule (Social Content has no maximum for comments); same limit as posts.
const COMMENT_MAX = 1000
const FOCUS = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'

// Author header data for a post or comment: the viewer's own Profile, or the published Profile
// directory card of another user (no card → neutral label, no link).
function useAuthor(authorUserId, createdAt) {
  const sessionUserId = useSessionUserId()
  const mine = Boolean(sessionUserId) && authorUserId === sessionUserId
  const { profile } = useMyProfile()
  const ownAvatar = useAvatarImage(mine ? profile : null)
  const person = usePersonCard(authorUserId, { enabled: !mine })
  const otherAvatar = usePersonAvatar(mine ? null : person.card)
  const author = socialAuthor(authorUserId, { sessionUserId, card: person.card, ownName: mine ? profile?.fullName?.trim() || null : null, createdAt })
  const href = mine ? ROUTES.me : author.kind ? profilePathFor(authorUserId, author.kind) : null
  return { author, href, avatar: mine ? ownAvatar : otherAvatar, mine }
}

function Comment({ comment, postId }) {
  const { author, href, avatar, mine } = useAuthor(comment.authorUserId, comment.createdAt)
  const like = useSetCommentLike()
  const remove = useDeleteComment()
  const [failure, setFailure] = useState('')
  const toggleLike = () => {
    setFailure('')
    like.mutate({ commentId: comment.id, postId, liked: !comment.liked }, { onError: error => setFailure(getSocialErrorMessage(error, 'like')) })
  }
  const deleteComment = () => {
    setFailure('')
    remove.mutate({ commentId: comment.id, postId }, { onError: error => setFailure(getSocialErrorMessage(error, 'delete')) })
  }
  return (
    <li data-comment-id={comment.id} className="flex min-w-0 gap-2">
      <Avatar initials={author.initials} name={author.name} userId={comment.authorUserId} size="sm" src={avatar.src} onError={avatar.onError} onLoad={avatar.onLoad} />
      <div className="min-w-0 flex-1">
        <div className="rounded-lg bg-stone-50 px-3 py-2 text-sm">
          <div className="flex flex-wrap items-baseline gap-x-2">
            {href ? <Link to={href} className={`rounded-sm font-semibold text-stone-900 hover:underline ${FOCUS}`}>{author.name}</Link>
              : <span className="font-semibold text-stone-900">{author.name}</span>}
            {comment.createdAt > 0 && <time dateTime={new Date(comment.createdAt).toISOString()} title={new Date(comment.createdAt).toLocaleString()} className="text-xs text-stone-500">{relativeTime(comment.createdAt)}</time>}
          </div>
          <p className="mt-1 whitespace-pre-wrap [overflow-wrap:anywhere] text-stone-700">{comment.content}</p>
        </div>
        <div className="mt-1 flex flex-wrap items-center gap-x-3 gap-y-1 px-1 text-xs">
          <button type="button" onClick={toggleLike} disabled={like.isPending} aria-pressed={comment.liked} aria-label={`Like comment by ${author.name}`}
            className={`inline-flex items-center gap-1 rounded-sm font-medium ${comment.liked ? 'text-primary' : 'text-stone-500 hover:text-primary'} ${FOCUS}`}>
            <ThumbUpIcon className="h-3.5 w-3.5" />{comment.liked ? 'Liked' : 'Like'}
          </button>
          {comment.likeCount > 0 && <span className="text-stone-500">{comment.likeCount} {comment.likeCount === 1 ? 'like' : 'likes'}</span>}
          {mine && <button type="button" disabled={remove.isPending} onClick={deleteComment} className={`rounded-sm text-stone-500 hover:text-primary ${FOCUS}`}>{remove.isPending ? 'Deleting…' : 'Delete'}</button>}
        </div>
        {failure && <p role="alert" className="mt-1 px-1 text-xs text-red-700">{failure}</p>}
      </div>
    </li>
  )
}

function Comments({ postId }) {
  const comments = usePostComments(postId)
  const create = useCreateComment()
  const [text, setText] = useState('')
  const [failure, setFailure] = useState('')
  const content = text.trim()
  // The API answers newest first; show the conversation oldest → newest, earlier pages on top.
  const items = (comments.data?.pages ?? []).flatMap(p => p.items).slice().reverse()
  const total = comments.data?.pages?.[0]?.total ?? 0
  async function submit(event) {
    event.preventDefault()
    if (!content || content.length > COMMENT_MAX || create.isPending) return
    setFailure('')
    try {
      await create.mutateAsync({ postId, content })
      setText('')
    } catch (error) {
      setFailure(getSocialErrorMessage(error, 'comment'))
    }
  }
  return (
    <section aria-label="Comments" className="space-y-3 border-t border-stone-100 py-3">
      {comments.isPending ? <p role="status" className="text-xs text-stone-500">Loading comments…</p>
        : comments.isError ? <div role="alert" className="text-xs text-red-700">{getSocialErrorMessage(comments.error, 'load')} <button type="button" onClick={() => comments.refetch()} className={`rounded-sm font-semibold underline ${FOCUS}`}>Try again</button></div>
          : !items.length ? <p className="text-xs text-stone-500">No comments yet.</p>
            : <>
              {comments.hasNextPage && <button type="button" onClick={() => comments.fetchNextPage()} disabled={comments.isFetchingNextPage}
                className={`rounded-sm text-xs font-semibold text-primary hover:underline ${FOCUS}`}>{comments.isFetchingNextPage ? 'Loading…' : `View earlier comments (${Math.max(0, total - items.length)})`}</button>}
              <ul className="space-y-3">{items.map(comment => <Comment key={comment.id} comment={comment} postId={postId} />)}</ul>
            </>}
      <form onSubmit={submit} noValidate className="space-y-2">
        <TextAreaField id={`comment-${postId}`} label="Add a comment" rows={2} maxLength={COMMENT_MAX} value={text} disabled={create.isPending} onChange={event => { setText(event.target.value); setFailure('') }} />
        <div aria-live="polite">{failure && <p role="alert" className="text-xs text-red-700">{failure}</p>}</div>
        <div className="flex justify-end"><PillButton type="submit" variant="solid" disabled={!content || create.isPending}>{create.isPending ? 'Posting…' : 'Comment'}</PillButton></div>
      </form>
    </section>
  )
}

// A Social Content post: author (name, photo, role, exact time, profile link), real likes,
// paged comments with likes, image, and delete for the author only (Backend rule).
// `post.liked === null` (an entry that does not carry the viewer's like state, e.g. from Feed)
// reads it once from GET /posts/{id}. `follow` = { followed, pending, toggle, error } when the
// author can be followed (SOCIAL-04); without it no follow control is shown.
export function SocialPostCard({ post: listed, onDismiss, onSend, follow = null }) {
  // A Feed entry is a preview (500 characters, no like state): the post itself gives the full
  // text, image, counts and the viewer's like. A post deleted before the Feed caught up is hidden.
  const detail = useSocialPostDetail(listed.id, { enabled: listed.preview === true || listed.liked == null })
  const gone = detail.error?.response?.status === 404
  const post = detail.data
    ? { ...listed, content: detail.data.content, imageObjectKey: detail.data.imageObjectKey, liked: detail.data.liked, engagement: detail.data.engagement, preview: false }
    : listed
  const { author, href, avatar, mine } = useAuthor(post.authorUserId, post.createdAt)
  const image = usePostImageUrl(post.id, { enabled: Boolean(post.imageObjectKey) })
  const like = useSetPostLike()
  const remove = useDeleteSocialPost()
  const [saved, toggleSaved] = usePostSaved(post.id)
  const [commentsOpen, setCommentsOpen] = useState(false)
  const [confirmDelete, setConfirmDelete] = useState(false)
  const [failure, setFailure] = useState('')
  const toggleLike = async () => {
    if (post.liked == null) return
    setFailure('')
    try { await like.mutateAsync({ postId: post.id, liked: !post.liked }) } catch (error) { setFailure(getSocialErrorMessage(error, 'like')) }
  }
  const deletePost = async () => {
    setConfirmDelete(false); setFailure('')
    try { await remove.mutateAsync(post.id) } catch (error) { setFailure(getSocialErrorMessage(error, 'delete')) }
  }
  if (gone) return null
  return (
    <Card as="article" padding={POST_HEADER_TOKENS.cardPadding} className={HOME_STYLES.postCard}>
      <div data-social-post-id={post.id} data-post-source={listed.source}>
        <PostHeader author={author} authorHref={href} avatar={avatar} publishedAt={post.createdAt || null}
          showFollow={Boolean(follow) && !mine} followed={Boolean(follow?.followed)} followPending={Boolean(follow?.pending)} onToggleFollow={follow?.toggle}
          menu={onDismiss || mine ? <OverflowMenu label="Post options" items={[
            ...(onDismiss ? [{ label: 'Hide post', onSelect: () => onDismiss(post.id) }] : []),
            ...(mine ? [{ label: remove.isPending ? 'Deleting…' : 'Delete post', disabled: remove.isPending, onSelect: () => setConfirmDelete(true) }] : []),
          ]} /> : false} />
        {follow?.error && <p role="alert" className="px-4 pb-2 text-xs text-red-700">{follow.error}</p>}
        <div className={`${POST_HEADER_TOKENS.bodySpacing}`}>
          <TextBody content={post.content} />
          {post.imageObjectKey && <div className="pb-3">
            {image.isSuccess && image.data ? <PostPhoto src={image.data} />
              : image.isError ? <p role="alert" className="text-xs text-red-700">The image could not be loaded.</p>
                : <p role="status" className="text-xs text-stone-500">Loading image…</p>}
          </div>}
          <PostActionBar postId={post.id} saved={saved} onToggleSaved={toggleSaved} onSend={onSend}
            liked={Boolean(post.liked)} likeCount={post.engagement.likes} likeBusy={like.isPending || post.liked == null} onToggleLike={toggleLike}
            commentCount={post.engagement.comments} commentsOpen={commentsOpen} onComment={() => setCommentsOpen(open => !open)} />
          {failure && <p role="alert" className="px-4 pb-2 text-xs text-red-700">{failure}</p>}

          {commentsOpen && <Comments postId={post.id} />}
        </div>
      </div>
      <ConfirmDialog open={confirmDelete} title="Delete this post? Its comments and likes are removed too." confirmLabel="Delete post" cancelLabel="Keep post" onCancel={() => setConfirmDelete(false)} onConfirm={deletePost} />
    </Card>
  )
}
