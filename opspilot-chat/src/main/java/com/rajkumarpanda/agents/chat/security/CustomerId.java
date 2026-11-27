package com.rajkumarpanda.agents.chat.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The signed-in customer's ID, as a controller parameter. It comes from
 * the authenticated user, never from the request, so nobody can ask about
 * another customer by changing a header.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface CustomerId {
}
