import { useState } from 'react'
import { Link } from 'react-router-dom'
import { adminApi, getAdminErrorMessage, useAdminMutation, useAdminQuery } from '@/entities/admin'
import { ROUTES } from '@/shared/config'
import { Card, PillButton } from '@/shared/ui'
import { AdminPage, ConfirmAction, FieldNote, Pager, QueryState, StatusPill, statusTone } from '@/widgets/admin-layout'
import { formatDateTime, shortId } from '@/pages/admin/model/format'

const SIZE = 10

// Social Content moderation (ADMIN): every post and comment, hidden ones included, newest first.
// Hiding removes the item from the feed; restoring brings it back. Nothing is deleted.
export function AdminModerationPage() {
  const [page, setPage] = useState(0)
  const [openPost, setOpenPost] = useState(null)
  const posts = useAdminQuery(['moderation', 'posts', page], signal => adminApi.listModerationPosts({ page, size: SIZE, signal }), { paged: true })
  const action = useAdminMutation(({ kind, id, hidden }) => adminApi.moderate(kind, id, hidden), [['moderation']])
  const [confirm, setConfirm] = useState(null)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const ask = next => { setError(''); setNotice(''); setConfirm(next) }
  async function run() {
    try { await action.mutateAsync(confirm); setNotice(`${confirm.kind === 'posts' ? 'Post' : 'Comment'} ${confirm.hidden ? 'hidden' : 'restored'}.`); setConfirm(null) } catch (failure) { setError(getAdminErrorMessage(failure)) }
  }
  const items = posts.data?.items ?? []
  return <AdminPage title="Moderation" description="Posts and comments from Social Content, hidden ones included.">
    <FieldNote notice={notice} />
    <QueryState query={posts} errorMessage={failure => getAdminErrorMessage(failure, 'Nothing was loaded')} empty={posts.isSuccess && !items.length ? 'No posts yet.' : ''}>
      <ul className="space-y-3">{items.map(post => <li key={post.id} data-moderation-post={post.id}><Card padding="compact">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div className="min-w-0 flex-1">
            <p className="text-xs text-stone-500"><Link to={ROUTES.admin.user(post.authorUserId)} className="hover:underline">Author {shortId(post.authorUserId)}</Link> · {formatDateTime(post.createdAt)} · {post.likeCount ?? 0} likes · {post.commentCount ?? 0} comments{post.imageObjectKey ? ' · with image' : ''}</p>
            <p className="mt-2 whitespace-pre-wrap break-words text-sm text-stone-800">{post.content}</p>
          </div>
          <div className="flex shrink-0 flex-col items-end gap-2">
            <StatusPill value={post.status} tone={statusTone(post.status)} />
            {post.status === 'HIDDEN'
              ? <PillButton disabled={action.isPending} aria-label={`Restore post ${shortId(post.id)}`} onClick={() => ask({ kind: 'posts', id: post.id, hidden: false })}>Restore</PillButton>
              : <PillButton disabled={action.isPending} aria-label={`Hide post ${shortId(post.id)}`} onClick={() => ask({ kind: 'posts', id: post.id, hidden: true })}>Hide</PillButton>}
            <PillButton onClick={() => setOpenPost(openPost === post.id ? null : post.id)} aria-expanded={openPost === post.id}>{openPost === post.id ? 'Hide comments' : 'Comments'}</PillButton>
          </div>
        </div>
        {openPost === post.id && <PostComments postId={post.id} busy={action.isPending} onAsk={ask} />}
      </Card></li>)}</ul>
      <Pager page={page} size={SIZE} total={posts.data?.totalElements} onPage={setPage} busy={posts.isFetching} />
    </QueryState>
    <ConfirmAction open={Boolean(confirm)} title={confirm ? `${confirm.hidden ? 'Hide' : 'Restore'} this ${confirm.kind === 'posts' ? 'post' : 'comment'}?` : ''}
      description={confirm?.hidden ? 'It disappears from the feed for everyone. You can restore it later.' : 'It becomes visible again.'}
      confirmLabel={confirm?.hidden ? 'Hide' : 'Restore'} busy={action.isPending} error={error} onCancel={() => setConfirm(null)} onConfirm={run} />
  </AdminPage>
}

function PostComments({ postId, busy, onAsk }) {
  const [page, setPage] = useState(0)
  const comments = useAdminQuery(['moderation', 'comments', postId, page], signal => adminApi.listModerationComments(postId, { page, size: 20, signal }), { paged: true })
  const items = comments.data?.items ?? []
  return <div className="mt-3 border-t border-stone-100 pt-3">
    <QueryState query={comments} errorMessage={failure => getAdminErrorMessage(failure, 'Nothing was loaded')} empty={comments.isSuccess && !items.length ? 'No comments.' : ''}>
      <ul className="divide-y divide-stone-100">{items.map(comment => <li key={comment.id} data-moderation-comment={comment.id} className="flex flex-wrap items-start justify-between gap-2 py-2 text-sm">
        <div className="min-w-0 flex-1"><p className="text-xs text-stone-500">Author {shortId(comment.authorUserId)} · {formatDateTime(comment.createdAt)}</p><p className="mt-1 whitespace-pre-wrap break-words text-stone-800">{comment.content}</p></div>
        <div className="flex items-center gap-2"><StatusPill value={comment.status} tone={statusTone(comment.status)} />
          {comment.status === 'HIDDEN'
            ? <PillButton disabled={busy} onClick={() => onAsk({ kind: 'comments', id: comment.id, hidden: false })}>Restore</PillButton>
            : <PillButton disabled={busy} onClick={() => onAsk({ kind: 'comments', id: comment.id, hidden: true })}>Hide</PillButton>}</div>
      </li>)}</ul>
      {comments.data?.totalElements > 20 && <Pager page={page} size={20} total={comments.data.totalElements} onPage={setPage} busy={comments.isFetching} />}
    </QueryState>
  </div>
}
