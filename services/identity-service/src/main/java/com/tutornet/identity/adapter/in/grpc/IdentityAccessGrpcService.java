package com.tutornet.identity.adapter.in.grpc;

import com.tutornet.contracts.identity.v1.GetAccessContextRequest;
import com.tutornet.contracts.identity.v1.GetAccessContextResponse;
import com.tutornet.contracts.identity.v1.IdentityAccessServiceGrpc;
import com.tutornet.identity.application.port.in.AccountOperations;
import com.tutornet.identity.application.usecase.AccountFailure;
import io.grpc.Context;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

@Component
public final class IdentityAccessGrpcService extends IdentityAccessServiceGrpc.IdentityAccessServiceImplBase {
    private final AccountOperations accounts;

    @Autowired
    public IdentityAccessGrpcService(ObjectProvider<AccountOperations> accounts) {
        this(accounts.getIfAvailable());
    }

    IdentityAccessGrpcService(AccountOperations accounts) {
        this.accounts = accounts;
    }

    @Override
    public void getAccessContext(
            GetAccessContextRequest request, StreamObserver<GetAccessContextResponse> responseObserver) {
        try {
            UUID userId = canonicalUuid(request.getUserId());
            checkCancelled();
            if (accounts == null) {
                fail(
                        responseObserver,
                        Status.UNAVAILABLE.withDescription("Identity account lookup is temporarily unavailable."));
                return;
            }
            AccountOperations.AccessContext context = accounts.accessContext(userId);
            checkCancelled();
            responseObserver.onNext(GetAccessContextResponse.newBuilder()
                    .setUserId(context.userId().toString())
                    .addAllRoles(context.roles())
                    .setAccountEnabled(context.accountEnabled())
                    .setVersion(context.version())
                    .build());
            responseObserver.onCompleted();
        } catch (IllegalArgumentException ex) {
            fail(responseObserver, Status.INVALID_ARGUMENT.withDescription("User ID must be a canonical UUID."));
        } catch (AccountFailure ex) {
            if (ex.code() == AccountFailure.Code.NOT_FOUND) {
                fail(responseObserver, Status.NOT_FOUND.withDescription("Identity account was not found."));
            } else {
                fail(responseObserver, Status.INTERNAL.withDescription("Identity access-context lookup failed."));
            }
        } catch (DataAccessException ex) {
            fail(
                    responseObserver,
                    Status.UNAVAILABLE.withDescription("Identity account lookup is temporarily unavailable."));
        } catch (StatusRuntimeException ex) {
            fail(responseObserver, ex.getStatus());
        } catch (RuntimeException ex) {
            fail(responseObserver, Status.INTERNAL.withDescription("Identity access-context lookup failed."));
        }
    }

    private static void checkCancelled() {
        Context context = Context.current();
        if (context.isCancelled()) {
            throw Status.fromThrowable(context.cancellationCause())
                    .withDescription("Request cancelled.")
                    .asRuntimeException();
        }
    }

    private static UUID canonicalUuid(String value) {
        if (value == null || !value.equals(value.toLowerCase(Locale.ROOT)) || value.length() != 36) {
            throw new IllegalArgumentException("not canonical");
        }
        UUID uuid = UUID.fromString(value);
        if (!uuid.toString().equals(value)) throw new IllegalArgumentException("not canonical");
        return uuid;
    }

    private static void fail(StreamObserver<GetAccessContextResponse> observer, Status status) {
        observer.onError(status.asRuntimeException());
    }
}
