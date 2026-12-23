import { REVIEW_STAGE_LABELS, type ReviewStage } from './types'

const CLASS: Record<ReviewStage, string> = {
  AWAITING_SUPERVISOR: 'awaiting-supervisor',
  AWAITING_ADMIN: 'awaiting-admin',
  REVIEWED: 'reviewed',
}

export function ReviewBadge({ stage }: { stage: ReviewStage }) {
  return <span className={`badge ${CLASS[stage]}`}>{REVIEW_STAGE_LABELS[stage]}</span>
}
