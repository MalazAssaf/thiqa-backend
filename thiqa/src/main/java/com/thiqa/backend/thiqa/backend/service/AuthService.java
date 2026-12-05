package com.thiqa.backend.thiqa.backend.service;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import com.thiqa.backend.thiqa.backend.dto.ResetPasswordRequest;
import com.thiqa.backend.thiqa.backend.entity.Role;
import com.thiqa.backend.thiqa.backend.entity.UserAccount;
import com.thiqa.backend.thiqa.backend.repository.UserAccountRepository;
import com.thiqa.backend.thiqa.backend.shared.CustomResponseException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuthService {

  private final UserAccountRepository userAccountRepository;
  private final VerificationService verificationService;
  private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

  public void verifyEmail(String email, String code) {
    UserAccount user = findByEmail(email);
    if (user.isEmailVerified()) {
      throw CustomResponseException.conflictException("This email is already verified.");
    }
    verificationService.checkCode(user, code);
    user.setEmailVerified(true);
    userAccountRepository.save(user);
  }

  public void resendCode(String email) {
    UserAccount user = findByEmail(email);
    if (user.isEmailVerified()) {
      throw CustomResponseException.conflictException("This email is already verified.");
    }
    verificationService.sendCode(user);
  }

  public void forgotPassword(String email) {
    userAccountRepository.findByEmail(email.trim().toLowerCase())
        .ifPresent(verificationService::sendResetCode);
  }

  public Role resetPassword(ResetPasswordRequest request) {
    UserAccount user = userAccountRepository.findByEmail(request.email().trim().toLowerCase())
        .orElseThrow(() -> CustomResponseException.badRequestException("The code is incorrect."));
    verificationService.checkCode(user, request.code());
    user.setPasswordHash(passwordEncoder.encode(request.password()));
    user.setEmailVerified(true);
    userAccountRepository.save(user);
    return user.getRole();
  }

  private UserAccount findByEmail(String email) {
    return userAccountRepository.findByEmail(email.trim().toLowerCase())
        .orElseThrow(() -> CustomResponseException.resourceNotFoundException("Account not found."));
  }
}
