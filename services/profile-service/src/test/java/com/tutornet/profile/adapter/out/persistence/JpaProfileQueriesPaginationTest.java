package com.tutornet.profile.adapter.out.persistence;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tutornet.profile.adapter.in.web.CertificateController;
import com.tutornet.profile.adapter.in.web.DetailsController;
import com.tutornet.profile.application.error.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.RequestParam;
import tools.jackson.databind.ObjectMapper;

class JpaProfileQueriesPaginationTest {
    private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID PROFILE_ID = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final UUID TUTOR_ID = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");

    private ProfileReadStore db;
    private JpaProfileQueries queries;

    @BeforeEach
    void setUp() {
        db = mock(ProfileReadStore.class);
        when(db.profile(USER_ID, false)).thenReturn(Map.of("id", PROFILE_ID));
        when(db.tutor(PROFILE_ID)).thenReturn(Map.of("id", TUTOR_ID));
        when(db.rows(anyString(), any(Object[].class))).thenReturn(List.of());
        queries = new JpaProfileQueries(db, null, null, new ObjectMapper());
    }

    @Test
    void collectionControllersKeepPageZeroAndSizeTwentyDefaults() throws Exception {
        assertDefaults(
                DetailsController.class.getMethod(
                        "list", Jwt.class, HttpServletRequest.class, int.class, int.class),
                2);
        assertDefaults(DetailsController.class.getMethod("areas", Jwt.class, int.class, int.class), 1);
        assertDefaults(CertificateController.class.getMethod("list", Jwt.class, int.class, int.class), 1);
    }

    @Test
    void everyCollectionUsesStableStorageOrderingAndOffsetContinuation() {
        for (int page : List.of(0, 1)) {
            queries.list(USER_ID, true, null, page, 20);
            queries.list(USER_ID, false, null, page, 21);
            queries.certificates(USER_ID, null, page, 22);
            queries.areas(USER_ID, page, 23);
        }

        assertOffsets("FROM educations", PROFILE_ID, 20, "ORDER BY created_at,id LIMIT ? OFFSET ?");
        assertOffsets("FROM tutor_experiences", TUTOR_ID, 21, "ORDER BY created_at,id LIMIT ? OFFSET ?");
        assertOffsets("FROM tutor_certificates", TUTOR_ID, 22, "ORDER BY created_at,id LIMIT ? OFFSET ?");
        assertOffsets("FROM tutor_teaching_areas", TUTOR_ID, 23, "ORDER BY l.id LIMIT ? OFFSET ?");
    }

    @Test
    void eachCollectionRejectsNegativePagesAndSizesAboveOneHundred() {
        assertAll(
                () -> assertInvalidBounds(() -> queries.list(USER_ID, true, null, -1, 20)),
                () -> assertInvalidBounds(() -> queries.list(USER_ID, false, null, 0, 101)),
                () -> assertInvalidBounds(() -> queries.certificates(USER_ID, null, -1, 20)),
                () -> assertInvalidBounds(() -> queries.certificates(USER_ID, null, 0, 101)),
                () -> assertInvalidBounds(() -> queries.areas(USER_ID, -1, 20)),
                () -> assertInvalidBounds(() -> queries.areas(USER_ID, 0, 101)),
                () -> assertInvalidBounds(() -> queries.list(USER_ID, true, null, 1_000_001, 20)),
                () -> assertInvalidBounds(() -> queries.areas(USER_ID, 0, 0)));
    }

    private void assertOffsets(String table, UUID owner, int size, String orderAndLimit) {
        ArgumentCaptor<Long> offsets = ArgumentCaptor.forClass(Long.class);
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(db, times(2)).rows(sql.capture(), eq(owner), eq(size), offsets.capture());
        assertEquals(List.of(0L, (long) size), offsets.getAllValues());
        assertEquals(2, sql.getAllValues().stream()
                .filter(value -> value.contains(table) && value.contains(orderAndLimit))
                .count());
    }

    private static void assertDefaults(Method method, int firstPageParameter) {
        RequestParam page = method.getParameters()[firstPageParameter].getAnnotation(RequestParam.class);
        RequestParam size = method.getParameters()[firstPageParameter + 1].getAnnotation(RequestParam.class);
        assertEquals("0", page.defaultValue());
        assertEquals("20", size.defaultValue());
    }

    private static void assertInvalidBounds(Runnable request) {
        assertThrows(ApiException.class, request::run);
    }
}
