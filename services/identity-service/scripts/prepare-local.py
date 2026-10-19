#!/usr/bin/env python3
"""Create local-only configuration without printing or overwriting credentials."""
from pathlib import Path
import os, secrets, subprocess, shlex
import bcrypt
root=Path(__file__).resolve().parents[1]
local=root/'.local'; local.mkdir(exist_ok=True,mode=0o700)
env=local/'runtime.env'
if env.exists():
    raise SystemExit('Existing .local/runtime.env preserved; use it to restart.')
keys=local/'keys'; keys.mkdir(exist_ok=True,mode=0o700)
private=keys/'private.pem'; public=keys/'public.pem'
if private.exists() or public.exists():
    if not (private.exists() and public.exists()): raise SystemExit('Incomplete key pair; inspect .local/keys.')
else:
    subprocess.run(['openssl','genpkey','-algorithm','RSA','-pkeyopt','rsa_keygen_bits:2048','-out',str(private)],check=True,stderr=subprocess.DEVNULL)
    subprocess.run(['openssl','pkey','-in',str(private),'-pubout','-out',str(public)],check=True,stderr=subprocess.DEVNULL)
    private.chmod(0o600)
credential=secrets.token_urlsafe(32)
values=dict(APP_PORT='8081',SERVER_ADDRESS='127.0.0.1',DB_URL='jdbc:postgresql://localhost:55435/identity_local',DB_USERNAME='identity_local',DB_PASSWORD=secrets.token_urlsafe(32),IDENTITY_AUTH_ENABLED='true',IDENTITY_ISSUER='http://localhost:8081',IDENTITY_AUDIENCE='tutornet-api',IDENTITY_KEY_ID='identity-local-1',IDENTITY_PRIVATE_KEY=str(private),IDENTITY_PUBLIC_KEY=str(public),IDENTITY_MAIL_FROM='identity@example.test',IDENTITY_VERIFICATION_URL='http://localhost:3000/verify-email',IDENTITY_RESET_URL='http://localhost:3000/reset-password',SMTP_HOST='localhost',SMTP_PORT='51025',SMTP_AUTH='false',SMTP_STARTTLS='false',IDENTITY_INTEGRATION_ENABLED='true',IDENTITY_INTEGRATION_CLIENT_ID='profile-service',IDENTITY_INTEGRATION_SECRET_HASH=bcrypt.hashpw(credential.encode(),bcrypt.gensalt(rounds=12)).decode(),IDENTITY_CLIENT_SECRET=credential)
fd=os.open(env,os.O_WRONLY|os.O_CREAT|os.O_EXCL,0o600)
with os.fdopen(fd,'w') as f:
    f.write('\n'.join(k+'='+shlex.quote(v) for k,v in values.items())+'\n')
print('Created .local/runtime.env and local signing keys; credentials were not printed.')
