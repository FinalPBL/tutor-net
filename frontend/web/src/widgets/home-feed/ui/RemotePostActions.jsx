import { useState } from 'react'
import { COMMENTS_PAGE_SIZE, usePostEngagement } from '@/features/feed/model/usePostEngagement'
import { PostActionBar } from '@/shared/ui'
import { PostComment } from '@/widgets/home-feed/ui/PostComment'

export function RemotePostActions({ post, saved, onToggleSaved, onSend }) {
  const [open, setOpen] = useState(false)
  const [draft, setDraft] = useState('')
  const [page, setPage] = useState(0)
  const { detail, comments, like, addComment } = usePostEngagement(post.id, open, page)
  const liked = Boolean(detail.data?.likedByActor)
  const totalPages = Math.ceil((comments.data?.totalElements ?? 0) / COMMENTS_PAGE_SIZE)
  const visibleComments = [...(comments.data?.items ?? [])].reverse()
  function submit(event) {
    event.preventDefault()
    const content = draft.trim()
    if (!content || addComment.isPending) return
    addComment.mutate(content, { onSuccess: () => { setDraft(''); setPage(0) } })
  }

  function showPreviousPageIfEmpty() {
    if (page > 0 && comments.data?.items.length === 1) setPage(page - 1)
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
        {visibleComments.map(comment => <PostComment key={comment.id} comment={comment} onDeleted={showPreviousPageIfEmpty} />)}
      </ul>
      {(totalPages > 1 || page > 0) &&
        <nav aria-label="Comment pages" className="flex flex-wrap items-center justify-between gap-2 border-t border-stone-100 pt-2 text-xs">
          <button type="button" disabled={page + 1 >= totalPages} onClick={() => setPage(page + 1)}
            className="rounded-md border border-stone-200 px-2.5 py-1.5 font-medium text-stone-700 disabled:opacity-40">Older comments</button>
          <span aria-live="polite" className="text-stone-600">
            {comments.isPending ? 'Loading page…' : 'Page ' + Math.max(1, totalPages - page) + ' of ' + Math.max(totalPages, page + 1)}
          </span>
          <button type="button" disabled={page === 0} onClick={() => setPage(page - 1)}
            className="rounded-md border border-stone-200 px-2.5 py-1.5 font-medium text-stone-700 disabled:opacity-40">Newer comments</button>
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
