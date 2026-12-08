package com.tutornet.skill.adapter.in.grpc;

import com.google.protobuf.Empty;
import com.tutornet.contracts.skill.v1.SkillValidationServiceGrpc;
import com.tutornet.contracts.skill.v1.ValidateActiveSubjectGradeRequest;
import com.tutornet.skill.application.port.in.ActiveSubjectGradeValidationPort;
import com.tutornet.skill.application.usecase.ActiveSubjectGradeValidationException;
import io.grpc.Context;
import io.grpc.Contexts;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

@Component
public final class SkillValidationGrpcService extends SkillValidationServiceGrpc.SkillValidationServiceImplBase {
    private final ActiveSubjectGradeValidationPort validation;

    public SkillValidationGrpcService(ActiveSubjectGradeValidationPort validation) {
        this.validation = validation;
    }

    @Override
    public void validateActiveSubjectGrade(
            ValidateActiveSubjectGradeRequest request, StreamObserver<Empty> responseObserver) {
        try {
            UUID subjectId = canonicalUuid(request.getSubjectId());
            UUID gradeId = canonicalUuid(request.getGradeId());
            validation.validate(subjectId, gradeId, SkillValidationGrpcService::checkCancelled);
            responseObserver.onNext(Empty.getDefaultInstance());
            responseObserver.onCompleted();
        } catch (IllegalArgumentException ex) {
            fail(
                    responseObserver,
                    Status.INVALID_ARGUMENT.withDescription("Subject and grade IDs must be canonical UUIDs."));
        } catch (ActiveSubjectGradeValidationException ex) {
            fail(responseObserver, statusFor(ex.reason()));
        } catch (DataAccessException ex) {
            fail(responseObserver, Status.UNAVAILABLE.withDescription("Skill catalog is temporarily unavailable."));
        } catch (RuntimeException ex) {
            Status cancellation = Contexts.statusFromCancelled(Context.current());
            if (cancellation != null) {
                fail(
                        responseObserver,
                        cancellation.withDescription("Request cancelled.").withCause(null));
            } else {
                fail(responseObserver, Status.INTERNAL.withDescription("Skill validation failed."));
            }
        }
    }

    private static Status statusFor(ActiveSubjectGradeValidationException.Reason reason) {
        return switch (reason) {
            case SUBJECT_NOT_FOUND, GRADE_NOT_FOUND -> Status.NOT_FOUND;
            case SUBJECT_NOT_ACTIVE, GRADE_NOT_ACTIVE -> Status.FAILED_PRECONDITION;
        };
    }

    private static void checkCancelled() {
        if (Context.current().isCancelled()) {
            throw new CancellationException();
        }
    }

    private static UUID canonicalUuid(String value) {
        if (value == null || !value.equals(value.toLowerCase(java.util.Locale.ROOT)) || value.length() != 36) {
            throw new IllegalArgumentException("not canonical");
        }
        UUID uuid = UUID.fromString(value);
        if (!uuid.toString().equals(value)) throw new IllegalArgumentException("not canonical");
        return uuid;
    }

    private static void fail(StreamObserver<Empty> observer, Status status) {
        observer.onError(status.asRuntimeException());
    }
}
