package com.tutornet.profile.adapter.in.web;

import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.servlet.http.HttpServletRequest;
import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.RequestParam;

class CollectionPaginationDefaultsTest {
    @Test
    void collectionControllersKeepPageZeroAndSizeTwentyDefaults() throws Exception {
        assertDefaults(
                DetailsController.class.getMethod("list", Jwt.class, HttpServletRequest.class, int.class, int.class),
                2);
        assertDefaults(DetailsController.class.getMethod("areas", Jwt.class, int.class, int.class), 1);
        assertDefaults(CertificateController.class.getMethod("list", Jwt.class, int.class, int.class), 1);
    }

    private static void assertDefaults(Method method, int firstPageParameter) {
        RequestParam page = method.getParameters()[firstPageParameter].getAnnotation(RequestParam.class);
        RequestParam size = method.getParameters()[firstPageParameter + 1].getAnnotation(RequestParam.class);
        assertEquals("0", page.defaultValue());
        assertEquals("20", size.defaultValue());
    }
}
