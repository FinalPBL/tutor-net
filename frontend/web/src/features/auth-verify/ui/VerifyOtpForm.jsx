import { useEffect, useRef, useState } from 'react'

export function VerifyOtpForm({ onSuccess }) {
  const [otp, setOtp] = useState(['', '', '', '', '', ''])
  const [secondsLeft, setSecondsLeft] = useState(42)
  const [error, setError] = useState('')
  const inputsRef = useRef([])

  useEffect(() => {
    if (secondsLeft <= 0) return

    const timer = setInterval(() => {
      setSecondsLeft((value) => value - 1)
    }, 1000)

    return () => clearInterval(timer)
  }, [secondsLeft])

  function handleChange(index, value) {
    const digit = value.replace(/\D/g, '').slice(-1)

    const nextOtp = [...otp]
    nextOtp[index] = digit
    setOtp(nextOtp)
    setError('')

    if (digit && index < 5) {
      inputsRef.current[index + 1]?.focus()
    }
  }

  function handleKeyDown(index, event) {
    if (event.key === 'Backspace' && !otp[index] && index > 0) {
      inputsRef.current[index - 1]?.focus()
    }
  }

  function handlePaste(event) {
    event.preventDefault()

    const pasted = event.clipboardData
      .getData('text')
      .replace(/\D/g, '')
      .slice(0, 6)

    if (!pasted) return

    const nextOtp = ['', '', '', '', '', '']

    pasted.split('').forEach((digit, index) => {
      nextOtp[index] = digit
    })

    setOtp(nextOtp)

    const nextIndex = Math.min(pasted.length, 5)
    inputsRef.current[nextIndex]?.focus()
  }

  function handleSubmit(event) {
    event.preventDefault()

    const code = otp.join('')

    if (code.length !== 6) {
      setError('Please enter the 6-digit verification code')
      return
    }


    // TODO:
    // Gọi API verify OTP sau khi backend contract được xác nhận.

    onSuccess?.()
  }

  function handleResend() {
    if (secondsLeft > 0) return


    // TODO:
    // Gọi API resend OTP.

    setOtp(['', '', '', '', '', ''])
    setError('')
    setSecondsLeft(42)

    inputsRef.current[0]?.focus()
  }

  const formattedTime = `00:${String(secondsLeft).padStart(2, '0')}`

  return (
    <form
      onSubmit={handleSubmit}
      className="flex w-full max-w-[440px] flex-col"
    >
      <p className="mb-2 text-xs text-neutral-500">
        Step 2/5 — Verify account
      </p>

      <h2 className="text-3xl font-medium">
        Verify your account
      </h2>

      <p className="mb-8 mt-2 text-sm leading-relaxed text-neutral-500">
        We sent a 6-digit verification code to your email or phone number.
      </p>

      <label className="mb-3 text-sm font-medium">
        Verification code
      </label>

      <div
        className="mb-3 grid grid-cols-6 gap-2"
        onPaste={handlePaste}
      >
        {otp.map((digit, index) => (
          <input
            key={index}
            ref={(element) => {
              inputsRef.current[index] = element
            }}
            type="text"
            inputMode="numeric"
            maxLength={1}
            value={digit}
            onChange={(event) =>
              handleChange(index, event.target.value)
            }
            onKeyDown={(event) =>
              handleKeyDown(index, event)
            }
            className={`h-14 w-full rounded-lg border bg-field
                        text-center text-xl font-semibold outline-none
                        transition focus:bg-white focus:outline-2
                        focus:-outline-offset-1
                        ${
                          error
                            ? 'border-red-500 focus:outline-red-500'
                            : 'border-neutral-300 focus:outline-primary'
                        }`}
          />
        ))}
      </div>

      {error && (
        <p className="mb-4 text-sm text-red-600">
          {error}
        </p>
      )}

      <div className="mb-8 flex items-center justify-between text-sm">
        <span className="text-neutral-500">
          Didn't receive the code?
        </span>

        {secondsLeft > 0 ? (
          <span className="text-neutral-400">
            Resend in {formattedTime}
          </span>
        ) : (
          <button
            type="button"
            onClick={handleResend}
            className="cursor-pointer font-medium text-primary hover:underline"
          >
            Resend code
          </button>
        )}
      </div>

      <button
        type="submit"
        className="h-12 cursor-pointer rounded-full bg-primary
                   text-sm font-medium text-white transition
                   hover:bg-primary-dark"
      >
        Verify account
      </button>

      <button
        type="button"
        className="mt-4 cursor-pointer text-sm text-neutral-500
                   hover:text-primary hover:underline"
      >
        Change email or phone number
      </button>
    </form>
  )
}