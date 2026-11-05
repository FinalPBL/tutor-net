import { createRoot } from 'react-dom/client'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { FindRequestsPage } from '@/pages/find-requests'
import { getCurrentUser } from '@/entities/user'
import '@/app/index.css'

const currentUser = getCurrentUser()
const originalRoles = currentUser.roles
const router = createMemoryRouter([
  { path: '/tutor', element: <FindRequestsPage key="tutor" /> },
  { path: '/learner', element: <FindRequestsPage key="learner" /> },
], { initialEntries: ['/tutor'] })
createRoot(document.getElementById('root')).render(<RouterProvider router={router} />)

const pause = () => new Promise(resolve => setTimeout(resolve, 25))
async function waitFor(read) {
  for (let attempt = 0; attempt < 200; attempt++) {
    const value = read()
    if (value) return value
    await pause()
  }
  throw new Error('Timed out waiting for browser state: ' + read.toString())
}
const assert = (value, message) => { if (!value) throw new Error(message) }
const button = label => [...document.querySelectorAll('button')].find(item => item.textContent.trim() === label && !item.closest('dialog:not([open])'))

async function run() {
  const checks = []
  await waitFor(() => document.querySelector('[data-testid="three-column-layout"]'))
  assert(document.body.textContent.includes('Matching your profile'), 'Tutor branch must show recommendations')
  assert(!button('Create request'), 'Tutor branch must not show learner create-request CTA')
  checks.push('default tutor recommendations without learner CTA')

  currentUser.roles = ['learner']
  await router.navigate('/learner')
  const trigger = await waitFor(() => button('Create request'))
  trigger.focus()
  trigger.click()
  const dialog = await waitFor(() => document.querySelector('dialog[open]'))
  assert(dialog.querySelector('h2')?.textContent === 'Create tutor request', 'Learner CTA must open the create tutor request dialog')
  const cancel = [...dialog.querySelectorAll('button')].find(item => item.textContent.trim() === 'Cancel')
  cancel.click()
  await waitFor(() => !document.querySelector('dialog[open]'))
  assert(document.activeElement === trigger, 'Cancel must restore focus to the learner CTA')

  trigger.click()
  await waitFor(() => document.querySelector('dialog[open]'))
  document.querySelector('dialog[open]').dispatchEvent(new Event('cancel', { cancelable: true }))
  await waitFor(() => !document.querySelector('dialog[open]'))
  assert(document.activeElement === trigger, 'Dialog cancel event must close the dialog and restore focus to the learner CTA')
  checks.push('learner request dialog cancel event closes dialog and restores focus')
  currentUser.roles = originalRoles
  return checks
}

run().then(checks => {
  const output = document.createElement('pre')
  output.id = 'browser-results'
  output.textContent = JSON.stringify({ success: true, checks })
  document.body.append(output)
}).catch(error => {
  currentUser.roles = originalRoles
  const output = document.createElement('pre')
  output.id = 'browser-results'
  output.textContent = JSON.stringify({ success: false, error: error.stack })
  document.body.append(output)
})
