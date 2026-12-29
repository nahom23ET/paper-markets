import { Link } from 'react-router'

export default function NotFoundPage() {
  return (
    <div className="py-20 text-center">
      <h1 className="text-4xl font-extrabold tracking-tight">This page does not exist</h1>
      <Link to="/" className="text-brand mt-4 inline-block font-semibold underline">
        Back to markets
      </Link>
    </div>
  )
}
