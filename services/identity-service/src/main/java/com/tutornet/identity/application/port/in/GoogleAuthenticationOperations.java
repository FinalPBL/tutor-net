package com.tutornet.identity.application.port.in;

public interface GoogleAuthenticationOperations {
    AuthOperations.Tokens login(String idToken);

    void link(AccountOperations.Caller caller, String idToken, String password);
}
