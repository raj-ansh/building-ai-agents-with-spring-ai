package com.rajkumarpanda.agents.chat.security;

import org.springframework.core.MethodParameter;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Resolves @CustomerId from the authenticated user. A signed-in user who
 * is not a customer, such as a staff member, gets 403 Forbidden.
 */
class CustomerIdResolver implements HandlerMethodArgumentResolver {

    private final CustomerDirectory customers;

    CustomerIdResolver(CustomerDirectory customers) {
        this.customers = customers;
    }

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CustomerId.class);
    }

    @Override
    public Long resolveArgument(MethodParameter parameter,
            ModelAndViewContainer mav, NativeWebRequest request,
            WebDataBinderFactory binders) {
        Authentication user = SecurityContextHolder.getContext()
                .getAuthentication();
        if (user == null || !user.isAuthenticated()) {
            throw new AccessDeniedException("Not signed in");
        }
        return customers.customerIdFor(user.getName())
                .orElseThrow(() -> new AccessDeniedException(
                        "Only customers can use this endpoint"));
    }
}
