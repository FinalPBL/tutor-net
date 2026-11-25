import { COMPOSER_ACTIONS, INITIAL_COMPOSER_STATE } from '@/features/create-post/model/constants'

export function composerReducer(state, action) {
  switch (action.type) {
    case COMPOSER_ACTIONS.EXPAND: return { ...state, expanded: true }
    case COMPOSER_ACTIONS.CHANGE: return { ...state, content: action.content }
    case COMPOSER_ACTIONS.CANCEL: return state.content.trim() || action.hasAttachments
      ? { ...state, confirmDiscard: true } : { ...INITIAL_COMPOSER_STATE }
    case COMPOSER_ACTIONS.KEEP: return { ...state, confirmDiscard: false }
    case COMPOSER_ACTIONS.DISCARD:
    case COMPOSER_ACTIONS.POSTED: return { ...INITIAL_COMPOSER_STATE }
    default: return state
  }
}
