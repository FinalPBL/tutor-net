import { By } from 'selenium-webdriver'

export const login = Object.freeze({
  identifier: By.id('identifier'),
  password: By.id('password'),
  submit: By.css('form button[type="submit"]'),
  showPassword: By.css('button[aria-label="Show password"]'),
  hidePassword: By.css('button[aria-label="Hide password"]'),
  signUp: By.css('form a[href="/register"]'),
  forgot: By.css('form a[href="/forgot-password"]'),
  error: By.css('form p.text-red-600'),
})

export const register = Object.freeze({
  email: By.id('identifier'),
  password: By.id('password'),
  confirm: By.id('confirmPassword'),
  terms: By.css('form input[type="checkbox"]'),
  submit: By.css('form button[type="submit"]'),
  alert: By.css('form [role="alert"]'),
  logIn: By.css('form a[href="/login"]'),
  termsLink: By.css('form a[href="/terms"]'),
  privacyLink: By.css('form a[href="/privacy"]'),
})

export const verify = Object.freeze({
  checkEmailTitle: By.id('check-email-title'),
  resultTitle: By.id('verification-title'),
  emailInput: By.id('verification-email'),
  resend: By.xpath("//form//button[@type='submit']"),
  requestNewLink: By.xpath("//a[normalize-space()='Request a new verification email']"),
  continueSignIn: By.xpath("//a[normalize-space()='Continue to Sign in']"),
})

export const header = Object.freeze({
  me: By.css('button[aria-label="Me"]'),
  menu: By.css('[role="menu"][aria-label="Account menu"]'),
  logout: By.xpath("//*[@role='menu']//button[normalize-space()='Log out']"),
})

export const DEMO_IDENTITY = /Quang Huy Nguyen|Demo Learner|Demo Tutor|learner@tutornet\.demo|tutor@tutornet\.demo/
export const GENERIC_LOGIN_ERROR = 'Incorrect email/username or password, or your email is not verified yet.'
