package com.abassistant.demo.temporal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Greeting Activities Implementation.
 *
 * In a real application, these would interact with actual external systems.
 */
public class GreetingActivitiesImpl implements GreetingActivities {

  private static final Logger log = LoggerFactory.getLogger(GreetingActivitiesImpl.class);

  @Override
  public String getUserInfo(String userId) {
    log.info("Activity: getUserInfo for userId={}", userId);

    // Simulate database lookup
    // In real code: return userRepository.findById(userId);
    return "User[name=DemoUser, email=demo@example.com]";
  }

  @Override
  public void sendNotification(String recipient, String message) {
    log.info("Activity: sendNotification to={}, message={}", recipient, message);

    // Simulate sending notification
    // In real code: emailService.send(recipient, message);
    System.out.println("📧 EMAIL SENT to " + recipient + ": " + message);
  }

  @Override
  public String getPersonalizedGreeting(String name) {
    log.info("Activity: getPersonalizedGreeting for name={}", name);

    // Simulate API call
    // In real code: return greetingApiClient.getGreeting(name);
    String[] greetings = {"Hello", "Hi", "Hey", "Howdy", "Greetings"};
    int index = (int) (Math.random() * greetings.length);
    return greetings[index];
  }
}
