package com.lexi.skills.pronunciation;

public interface PronunciationAssessor {

  boolean isConfigured();

  AzureAssessment assess(byte[] wavBytes, String referenceText);
}
