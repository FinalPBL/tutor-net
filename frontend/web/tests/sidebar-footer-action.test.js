// UI-REG-04: the sidebar card footer link (e.g. "Go to My Network") is a <Link>; its top rule and
// spacing only apply to a block box, otherwise the line is drawn through the text above it.
import { expect, test } from 'vitest'
import { HOME_STYLES } from '@/shared/ui/homeStyles'

test('the sidebar footer action is a block, so its divider sits below the card text', () => {
  const classes = HOME_STYLES.footerAction.split(' ')
  expect(classes).toEqual(expect.arrayContaining(['block', 'border-t', 'mt-4', 'pt-3']))
})
