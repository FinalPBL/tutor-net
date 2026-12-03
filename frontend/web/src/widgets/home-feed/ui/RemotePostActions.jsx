import { useState } from 'react'
import { usePostEngagement } from '@/features/feed/model/usePostEngagement'
import { PostActionBar } from '@/shared/ui'

export function RemotePostActions({ post, saved, onToggleSaved, onSend }) {
  const [open, setOpen] = useState(false)
  const [draft, setDraft] = useState('')
  const [page, setPage] = useState(0)
  const { detail, comments, like, addComment } = usePostEngagement(post.id, open, page)
  const liked = Boolean(detail.data?.likedByActor)
  function submit(event) {
    event.preventDefault()
    const content = draft.trim()
    if (!content || addComment.isPending) return
    addComment.mutate(content, { onSuccess: () => { setDraft(''); setPage(0) } })
  }

  return <>
    <PostActionBar postId={post.id} saved={saved} onToggleSaved={onToggleSaved} onSend={onSend}
      initialLikes={post.engagement?.likes ?? detail.data?.likeCount}
      commentCount={post.engagement?.comments} likeControl={{ liked, pending: !detail.isSuccess || like.isPending, toggle: () => like.mutate(!liked) }}
      onComment={() => setOpen(!open)} commentsOpen={open} />
    {like.isError && <p className="px-4 text-sm text-red-700" role="alert">Could not update your like. Please try again.</p>}
    {detail.isError && <p className="px-4 text-sm text-red-700" role="alert">Could not load your like status. <button type="button" onClick={() => detail.refetch()}>Retry</button></p>}
    {open && <section aria-label="Comments" className="space-y-3 border-t border-stone-200 px-4 py-3">
      {comments.isPending && <p role="status">Loading comments…</p>}
      {comments.isError && <p role="alert">Could not load comments. <button type="button" onClick={() => comments.refetch()}>Retry</button></p>}
      {comments.data?.items?.length === 0 && <p className="text-sm text-stone-600">No comments yet.</p>}
      <ul className="space-y-2">
        {comments.data?.items?.map(comment => <li key={comment.id} className="whitespace-pre-wrap break-words rounded bg-stone-50 p-2 text-sm">{comment.content}</li>)}
      </ul>
      {(page > 0 || (page + 1) * (comments.data?.size ?? 20) < (comments.data?.totalElements ?? 0)) &&
        <nav aria-label="Comment pages" className="flex gap-3 text-sm">
          <button type="button" disabled={page === 0} onClick={() => setPage(page - 1)}>Newer comments</button>
          <button type="button" disabled={!comments.data || (page + 1) * comments.data.size >= comments.data.totalElements}
            onClick={() => setPage(page + 1)}>Older comments</button>
        </nav>}
      <form onSubmit={submit} className="space-y-2">
        <textarea aria-label="Write a comment" value={draft} onChange={event => setDraft(event.target.value)}
          disabled={addComment.isPending} className="w-full rounded border border-stone-300 p-2 text-sm" />
        <button type="submit" disabled={!draft.trim() || addComment.isPending} className="rounded bg-primary px-3 py-1 text-sm text-white disabled:opacity-50">Send comment</button>
      </form>
      {addComment.isError && <p role="alert">Could not send your comment. Please try again.</p>}
    </section>}
  </>
}
