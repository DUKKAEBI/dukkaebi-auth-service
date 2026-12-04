package com.ducami.auth.adapter.in.grpc;

import static com.ducami.common.core.exception.CommonStatusCode.FORBIDDEN;
import static com.ducami.common.core.exception.CommonStatusCode.INVALID_INPUT;
import static com.ducami.common.core.exception.CommonStatusCode.NOT_FOUND;

import com.ducami.auth.application.port.in.UserSummaryQuery;
import com.ducami.contracts.user.v1.GetUserRequest;
import com.ducami.contracts.user.v1.GetUserResponse;
import com.ducami.contracts.user.v1.UserServiceGrpc;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class UserLookupGrpcService extends UserServiceGrpc.UserServiceImplBase {

    private final UserSummaryQuery userSummaryQuery;

    @Override
    public void getUser(GetUserRequest request, StreamObserver<GetUserResponse> responseObserver) {
        long userId = request.getUserId();
        if (userId <= 0) {
            throw INVALID_INPUT.failure();
        }

        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || !Long.toString(userId).equals(authentication.getName())) {
            throw FORBIDDEN.failure();
        }

        var user = userSummaryQuery.findUserSummary(userId).orElseThrow(NOT_FOUND::failure);
        var response =
                GetUserResponse.newBuilder()
                        .setUserId(user.id())
                        .setNickname(user.nickname())
                        .build();
        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }
}
