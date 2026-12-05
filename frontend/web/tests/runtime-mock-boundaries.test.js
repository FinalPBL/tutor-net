import { readFile } from 'node:fs/promises'
import { expect, test } from 'vitest'

test('notification production store has no fixture or test-mode business branch', async () => {
  const source = await readFile(new URL('../src/entities/notification/model/notificationStore.js', import.meta.url), 'utf8')
  expect(source).not.toMatch(/NOTIFICATION_FIXTURES|MODE === ['"]test['"]|MODE !== ['"]test['"]|Local demo inbox/)
})

test('conversation production store has no fixture dataset or test-mode business branch', async () => {
  const source = await readFile(new URL('../src/entities/conversation/model/conversationStore.js', import.meta.url), 'utf8')
  expect(source).not.toMatch(/testConversations|MODE === ['"]test['"]|conversation-mai|local-message-/)
})

test('onboarding production module has no test workspace or fake mutation API', async () => {
  const source = await readFile(new URL('../src/entities/onboarding/index.js', import.meta.url), 'utf8')
  expect(source).not.toMatch(/isTestEnvironment|MockOnboarding|MockTutor|sessionStorage|ui-preview|reviewMock/)
})

test('user production consumers do not select test transport or sample identities', async () => {
  const networkSource = await readFile(new URL('../src/entities/user/model/useRemoteNetwork.js', import.meta.url), 'utf8')
  const accountSource = await readFile(new URL('../src/features/account-mode/model/accountMode.js', import.meta.url), 'utf8')
  expect(networkSource).not.toMatch(/MODE|fixture|mock|demo/)
  expect(accountSource).not.toMatch(/MODE|source === ['"]sample['"]|Test fixture/)
})
