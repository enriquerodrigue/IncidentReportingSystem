import { useState, type InputHTMLAttributes } from 'react'

/** Password box with a Show/Hide button inside its right edge. */
export function PasswordInput({ id, ...inputProps }: InputHTMLAttributes<HTMLInputElement> & { id: string }) {
  const [visible, setVisible] = useState(false)
  return (
    <div className="password-field">
      <input id={id} {...inputProps} type={visible ? 'text' : 'password'} />
      <button
        type="button"
        className="toggle-password"
        onClick={() => setVisible((v) => !v)}
        aria-label={visible ? 'Hide password' : 'Show password'}
        aria-pressed={visible}
        aria-controls={id}
      >
        {visible ? 'Hide' : 'Show'}
      </button>
    </div>
  )
}
