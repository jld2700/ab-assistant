package com.abassistant.demo.temporal;

/**
 * Activities are the "glue code" that interacts with external systems.
 *
 * Activities can:
 * - Call external APIs
 * - Access databases
 * - Perform I/O operations
 * - Execute any business logic
 *
 * Activities are retryable, have timeouts, and can be executed on different workers.
 */
public interface GreetingActivities {

  /**
   * Simulates fetching user info from a database.
   */
  String getUserInfo(String userId);

  /**
   * Simulates sending a notification via email/SMS.
   */
  void sendNotification(String recipient, String message);

  /**
   * Simulates calling an external API to get a personalized greeting.
   */
  String getPersonalizedGreeting(String name);
}
