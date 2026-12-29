const compact = new Intl.NumberFormat('en-US', { notation: 'compact', maximumFractionDigits: 1 })
const credits = new Intl.NumberFormat('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
const quantity = new Intl.NumberFormat('en-US', { maximumFractionDigits: 2 })

export const formatCompact = (value) => compact.format(value ?? 0)
export const formatCredits = (value) => (value == null ? '-' : credits.format(value))
export const formatQuantity = (value) => (value == null ? '-' : quantity.format(value))

export function formatSigned(value) {
  if (value == null) return '-'
  return (value > 0 ? '+' : '') + credits.format(value)
}

/** Prices keep as many digits as they need: 0.5 is 0.50 and 0.997 stays 0.997. */
export function formatPrice(value) {
  if (value == null) return '-'
  return value.toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 4 })
}

export function formatChance(value) {
  if (value == null) return '-'
  if (value > 0 && value < 0.01) return '<1%'
  if (value > 0.99 && value < 1) return '>99%'
  return Math.round(value * 100) + '%'
}

/**
 * The middle of the quote, or the last trade when one side is empty. With a wide gap the middle
 * means little, so then it is the last trade as well, as long as it lies inside the gap.
 */
export function chance({ yesBid, yesAsk, lastPrice }) {
  if (yesBid != null && yesAsk != null) {
    const wide = roundPrice(yesAsk - yesBid) >= 0.1 && lastPrice != null
    return wide ? Math.min(Math.max(lastPrice, yesBid), yesAsk) : (yesBid + yesAsk) / 2
  }
  return lastPrice ?? yesBid ?? yesAsk ?? null
}

/** What a buyer pays for each side right now. */
export const buyPrices = ({ yesBid, yesAsk }) => ({
  yes: yesAsk ?? null,
  no: yesBid == null ? null : roundPrice(1 - yesBid),
})

export const formatDate = (iso) =>
  iso == null ? '-' : new Date(iso).toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' })

export const formatDateTime = (iso) =>
  iso == null
    ? '-'
    : new Date(iso).toLocaleString('en-US', { month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' })

export const profitClass = (value) =>
  value > 0 ? 'text-yes' : value < 0 ? 'text-no' : 'text-muted'

/** Floating point leaves tails such as 0.5800000000000001. Prices have at most 6 decimals. */
export const roundPrice = (value) => (value == null ? null : Math.round(value * 1e6) / 1e6)
