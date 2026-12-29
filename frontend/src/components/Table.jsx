/** Wide tables scroll inside their own box, so the page itself never scrolls sideways. */
export function Table({ label, children }) {
  return (
    <div className="-mx-4 overflow-x-auto px-4" role="region" aria-label={label} tabIndex={0}>
      <table className="[&_tbody_tr]:border-line w-full text-sm [&_tbody_tr]:border-t">{children}</table>
    </div>
  )
}

export const Th = ({ right, children }) => (
  <th scope="col" className={'text-muted px-2 pb-2 text-xs font-medium whitespace-nowrap ' + (right ? 'text-right' : 'text-left')}>
    {children}
  </th>
)

export const Td = ({ right, children }) => (
  <td className={'px-2 py-2.5 ' + (right ? 'text-right whitespace-nowrap tabular-nums' : '')}>{children}</td>
)
