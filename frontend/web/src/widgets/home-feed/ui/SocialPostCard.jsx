import { useState } from 'react'
import { useSessionUserId } from '@/entities/profile'
import {
  socialAuthor, useCreateComment, useDeleteComment, useDeleteSocialPost, usePostComments, usePostImageUrl, usePostSaved,
  usePublicAuthorName, useSetPostLike,
} from '@/entities/post'
import { POST_HEADER_TOKENS } from '@/shared/ui/cardHeaderTokens'
import { Card, ConfirmDialog, HOME_STYLES, PillButton, PostActionBar, PostHeader, TextAreaField } from '@/shared/ui'
import { TextBody } from '@/widgets/home-feed/ui/TextBody'
import { COMPOSER_TOKENS } from '@/widgets/home-feed/ui/composerTokens'
import { getSocialErrorMessage } from '@/entities/post'

// FE rule (Social Content has no maximum for comments); same limit as posts.
const COMMENT_MAX = 1000

function CommentAuthor({ authorUserId, sessionUserId }) {
  const publicName = usePublicAuthorName(authorUserId, { enabled: authorUserId !== sessionUserId })
  return <span className="font-semibold text-stone-900">{socialAuthor(authorUserId, { sessionUserId, publicName }).name}</span>
}

function Comments({ postId, sessionUserId }) {
  const comments = usePostComments(postId)
  const create = useCreateComment()
  const remove = useDeleteComment()
  const [text, setText] = useState('')
  const [failure, setFailure] = useState('')
  const content = text.trim()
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
    <section aria-label="Comments" className="space-y-3 border-t border-stone-200 px-4 py-3">
      {comments.isPending ? <p role="status" className="text-xs text-stone-500">Loading comments…</p>
        : comments.isError ? <p role="alert" className="text-xs text-red-700">{getSocialErrorMessage(comments.error, 'load')}</p>
          : !comments.data.items.length ? <p className="text-xs text-stone-500">No comments yet.</p>
            : <ul className="space-y-2">{comments.data.items.map(comment => (
              <li key={comment.id} data-comment-id={comment.id} className="rounded-lg bg-stone-50 px-3 py-2 text-sm">
                <div className="flex items-center justify-between gap-2">
                  <CommentAuthor authorUserId={comment.authorUserId} sessionUserId={sessionUserId} />
                  {comment.authorUserId === sessionUserId && <button type="button" disabled={remove.isPending} onClick={() => remove.mutate({ commentId: comment.id, postId })} className="text-xs text-stone-500 hover:text-primary">Delete</button>}
                </div>
                <p className="mt-1 whitespace-pre-wrap break-words text-stone-700">{comment.content}</p>
              </li>
            ))}</ul>}
      {comments.isSuccess && comments.data.total > comments.data.items.length && <p className="text-xs text-stone-500">Showing the first {comments.data.items.length} of {comments.data.total} comments.</p>}
      <form onSubmit={submit} noValidate className="space-y-2">
        <TextAreaField id={`comment-${postId}`} label="Add a comment" rows={2} maxLength={COMMENT_MAX} value={text} disabled={create.isPending} onChange={event => { setText(event.target.value); setFailure('') }} />
        <div aria-live="polite">{failure && <p role="alert" className="text-xs text-red-700">{failure}</p>}</div>
        <div className="flex justify-end"><PillButton type="submit" variant="solid" disabled={!content || create.isPending}>{create.isPending ? 'Posting…' : 'Comment'}</PillButton></div>
      </form>
    </section>
  )
}

// A Social Content post (GET /api/v1/posts): real likes, comments, image and delete for the author.
// Following people is not available (Social Graph is not part of this build), so it is not offered.
export function SocialPostCard({ post, onDismiss, onSend }) {
  const sessionUserId = useSessionUserId()
  const mine = Boolean(sessionUserId) && post.authorUserId === sessionUserId
  const publicName = usePublicAuthorName(post.authorUserId, { enabled: !mine })
  const author = socialAuthor(post.authorUserId, { sessionUserId, publicName, createdAt: post.createdAt })
  const image = usePostImageUrl(post.id, { enabled: Boolean(post.imageObjectKey) })
  const like = useSetPostLike()
  const remove = useDeleteSocialPost()
  const [saved, toggleSaved] = usePostSaved(post.id)
  const [commentsOpen, setCommentsOpen] = useState(false)
  const [confirmDelete, setConfirmDelete] = useState(false)
  const [failure, setFailure] = useState('')
  const toggleLike = async () => {
    setFailure('')
    try { await like.mutateAsync({ postId: post.id, liked: !post.liked }) } catch (error) { setFailure(getSocialErrorMessage(error, 'like')) }
  }
  const deletePost = async () => {
    setConfirmDelete(false); setFailure('')
    try { await remove.mutateAsync(post.id) } catch (error) { setFailure(getSocialErrorMessage(error, 'delete')) }
  }
  return (
    <Card as="article" padding={POST_HEADER_TOKENS.cardPadding} className={HOME_STYLES.postCard}>
      <div data-social-post-id={post.id}>
        <PostHeader author={author} showFollow={false} onDismiss={() => onDismiss?.(post.id)} />
        <div className={`${POST_HEADER_TOKENS.bodySpacing} rounded-lg border border-stone-200`}>
          <TextBody content={post.content} />
          {post.imageObjectKey && <div className="px-5 pb-4">
            {image.isSuccess && image.data ? <img src={image.data} alt="Post image" className={COMPOSER_TOKENS.photo} loading="lazy" />
              : image.isError ? <p role="alert" className="text-xs text-red-700">The image could not be loaded.</p>
                : <p role="status" className="text-xs text-stone-500">Loading image…</p>}
          </div>}
          <PostActionBar postId={post.id} saved={saved} onToggleSaved={toggleSaved} onSend={onSend}
            liked={post.liked} likeCount={post.engagement.likes} likeBusy={like.isPending} onToggleLike={toggleLike}
            commentCount={post.engagement.comments} commentsOpen={commentsOpen} onComment={() => setCommentsOpen(open => !open)} />
          {failure && <p role="alert" className="px-4 pb-2 text-xs text-red-700">{failure}</p>}
          {mine && <div className="flex justify-end px-4 pb-3"><button type="button" disabled={remove.isPending} onClick={() => setConfirmDelete(true)} className="text-xs font-medium text-stone-500 hover:text-primary">{remove.isPending ? 'Deleting…' : 'Delete post'}</button></div>}
          {commentsOpen && <Comments postId={post.id} sessionUserId={sessionUserId} />}
        </div>
      </div>
      <ConfirmDialog open={confirmDelete} title="Delete this post? Its comments and likes are removed too." confirmLabel="Delete post" cancelLabel="Keep post" onCancel={() => setConfirmDelete(false)} onConfirm={deletePost} />
    </Card>
  )
}
