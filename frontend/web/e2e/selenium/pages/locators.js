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
  myProfile: By.xpath("//*[@role='menu']//button[.//*[normalize-space()='My Profile'] or normalize-space()='My Profile']"),
})

export const profile = Object.freeze({
  edit: By.xpath("//button[normalize-space()='Edit Profile']"),
  name: By.id('profile-name'),
  phone: By.id('profile-phone'),
  bio: By.id('profile-bio'),
  save: By.xpath("//button[normalize-space()='Save Profile']"),
  finish: By.xpath("//form//button[@type='submit'][normalize-space()='Finish setup']"),
  retry: By.xpath("//*[@role='alert']//button[normalize-space()='Try again']"),
  removePhoto: By.xpath("//main//button[normalize-space()='Remove photo']"),
  confirm: label => By.xpath(`//dialog[@open]//button[normalize-space()='${label}']`),
})

export const education = Object.freeze({
  add: By.xpath("//main//button[normalize-space()='Add education']"),
  institution: By.id('education-institution'),
  degree: By.id('education-degree'),
  field: By.id('education-field'),
  start: By.id('education-start'),
  end: By.id('education-end'),
  description: By.id('education-description'),
  save: By.xpath("//form//button[@type='submit'][normalize-space()='Save education']"),
  edit: name => By.css(`button[aria-label="Edit education: ${name}"]`),
  remove: name => By.css(`button[aria-label="Delete education: ${name}"]`),
})

export const DEMO_IDENTITY = /Quang Huy Nguyen|Demo Learner|Demo Tutor|learner@tutornet\.demo|tutor@tutornet\.demo/
export const GENERIC_LOGIN_ERROR = 'Incorrect email/username or password, or your email is not verified yet.'

export const forgot = Object.freeze({
  email: By.id('reset-email'),
  submit: By.css('form button[type="submit"]'),
  success: By.xpath("//p[contains(., \"we've sent a password reset link\")]"),
  alert: By.css('form [role="alert"]'),
  inputError: By.xpath("//input[@id='reset-email']/ancestor::div[1]/following-sibling::p"),
  backToLogin: By.xpath("//a[normalize-space()='Back to Login']"),
})

export const reset = Object.freeze({
  password: By.id('password'),
  confirm: By.id('confirmPassword'),
  submit: By.css('form button[type="submit"]'),
  alert: By.css('form [role="alert"]'),
  confirmError: By.xpath("//input[@id='confirmPassword']/ancestor::div[1]/following-sibling::p"),
  heading: By.css('main h2'),
  requestNew: By.xpath("//a[normalize-space()='Request a new reset link']"),
})

export const loginNotice = By.xpath("//main//p[@role='status'][contains(., 'Your password has been updated')]")
export const RESET_SUCCESS_NOTICE = 'Your password has been updated. Sign in with your new password.'
export const FORGOT_SUCCESS_COPY = "If an account exists for this email, we've sent a password reset link. The link expires in 15 minutes. Check your Inbox and Spam/Junk folders. If you signed up with Google, sign in with Google instead."
