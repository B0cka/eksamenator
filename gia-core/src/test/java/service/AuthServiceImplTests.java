package service;

import com.B0cka.common.dto.EmailRequest;
import com.B0cka.ege.component.cache.EntitlementCache;
import com.B0cka.ege.component.security.CredentialGenerator;
import com.B0cka.ege.component.security.EmailVerify;
import com.B0cka.ege.component.security.JwtService;
import com.B0cka.ege.component.security.RefreshTokenService;
import com.B0cka.ege.dto.request.user.ConUserDto;
import com.B0cka.ege.dto.request.user.LoginRequestDto;
import com.B0cka.ege.dto.response.AuthResponseDtoWithDetails;
import com.B0cka.ege.enums.AuthProvider;
import com.B0cka.ege.entity.UserEntity;
import com.B0cka.ege.enums.PaymentRoleEnum;
import com.B0cka.ege.ex.UnauthorizedException;
import com.B0cka.ege.repository.UserRepository;
import com.B0cka.ege.service.MailService;
import com.B0cka.ege.service.impl.AuthServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTests {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtService jwtService;
    @Mock
    private RefreshTokenService refreshTokenService;
    @Mock
    private EmailVerify emailVerify;
    @Mock
    private MailService mailService;

    @Mock
    private EntitlementCache entitlementCache;

    @InjectMocks
    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(authService, "SITE_PATH", "http://localhost:8080/");
        ReflectionTestUtils.setField(authService, "FRONTEND_PATH", "/verify?token=");
        TestingAuthenticationToken auth = new TestingAuthenticationToken("fake-user-id", null);
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @Test
    void logout_shouldDeleteRefreshToken_whenTokenIsNotNull() {

        String token = "valid-token";
        authService.logout(token);
        verify(refreshTokenService).deleteRefreshToken(token);

    }

    @Test
    void register_guest_successful_test() {

        try (
                MockedStatic<UUID> uuidControl = mockStatic(UUID.class);
                MockedStatic<CredentialGenerator> credGen = mockStatic(CredentialGenerator.class)
        ) {

            UUID fakeUuid = mock(UUID.class);
            when(fakeUuid.toString()).thenReturn("мой-уникальный-id");
            uuidControl.when(UUID::randomUUID).thenReturn(fakeUuid);

            credGen.when(() -> CredentialGenerator.generatePassword(8)).thenReturn("12345678");
            credGen.when(CredentialGenerator::generateUsername).thenReturn("blabla");

            when(passwordEncoder.encode("12345678")).thenReturn("hashed");
            when(jwtService.generateToken(anyString(), anyList())).thenReturn("fake-access");
            when(refreshTokenService.createRefreshToken(anyString())).thenReturn("fake-refresh");

            AuthResponseDtoWithDetails response = authService.registerGuest();

            ArgumentCaptor<UserEntity> trap = ArgumentCaptor.forClass(UserEntity.class);
            verify(userRepository).save(trap.capture());
            UserEntity capturedUser = trap.getValue();


            assertThat(capturedUser.getUsername()).isEqualTo("blabla");
            assertThat(capturedUser.getExternalId()).isEqualTo("мой-уникальный-id");
            assertThat(capturedUser.getPasswordHash()).isEqualTo("hashed");
            assertThat(capturedUser.getRoles()).containsExactly("ROLE_USER");
            assertThat(response.getRefreshToken()).isEqualTo("fake-refresh");
            assertThat(response).isNotNull();
            assertThat(response.getAccessToken()).isEqualTo("fake-access");
        }

    }

    @Test
    void authorise_user_by_email_successful_test() {

        UserEntity user = UserEntity.builder()
                .roles(List.of("ROLE_USER"))
                .username("name")
                .authProvider(AuthProvider.LOCAL)
                .email("testEmail@gmai.com")
                .passwordHash("blablabla")
                .externalId("exid")
                .enabled(true)
                .build();

        LoginRequestDto dto = new LoginRequestDto("testEmail@gmai.com", "blablabla");

        when(userRepository.findByEmailAndAuthProvider(dto.getIdentifier(), AuthProvider.LOCAL)).thenReturn(Optional.ofNullable(user));
        when(passwordEncoder.matches(dto.getPassword(), user.getPasswordHash())).thenReturn(true);
        when(jwtService.generateToken(anyString(), anyList())).thenReturn("fake-access");
        when(refreshTokenService.createRefreshToken(anyString())).thenReturn("fake-refresh");

        AuthResponseDtoWithDetails authoriseUser = authService.authoriseUser(dto);
        verify(userRepository).findByEmailAndAuthProvider("testEmail@gmai.com", AuthProvider.LOCAL);

        assertThat(authoriseUser.getUsername()).isEqualTo("name");
        assertThat(authoriseUser.getUserId()).isEqualTo("exid");
        assertThat(authoriseUser.getRoles()).containsExactly("ROLE_USER");
        assertThat(authoriseUser.getRefreshToken()).isEqualTo("fake-refresh");
        assertThat(authoriseUser.getAccessToken()).isEqualTo("fake-access");

    }

    @Test
    void authorise_user_by_email_non_successful_test() {

        UserEntity user = UserEntity.builder()
                .roles(List.of("ROLE_USER"))
                .username("name")
                .email("testEmail@gmai.com")
                .passwordHash("blablabla")
                .authProvider(AuthProvider.LOCAL)
                .externalId("exid")
                .enabled(true)
                .build();

        LoginRequestDto dto = new LoginRequestDto("testEmail@gmai.com", "blablabla");

        when(userRepository.findByEmailAndAuthProvider(dto.getIdentifier(), AuthProvider.LOCAL)).thenReturn(Optional.ofNullable(user));
        when(passwordEncoder.matches(dto.getPassword(), user.getPasswordHash())).thenReturn(false);

        assertThatThrownBy(() -> authService.authoriseUser(dto))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("Неверные учетные данные");

    }

    @Test
    void authorise_user_by_email_non_successful_test_by_authProvider_be_email() {
        LoginRequestDto dto = new LoginRequestDto("testEmail@gmai.com", "blablabla");

        when(userRepository.findByEmailAndAuthProvider(dto.getIdentifier(), AuthProvider.LOCAL))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.authoriseUser(dto))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("Неверные учетные данные");

        verify(passwordEncoder, never()).matches(anyString(), anyString());
    }

    @Test
    void authorise_user_by_name_non_successful_test_by_authProvider() {
        UserEntity user = UserEntity.builder()
                .roles(List.of("ROLE_USER"))
                .username("name")
                .email("testEmail@gmai.com")
                .passwordHash(null)
                .authProvider(AuthProvider.VK)
                .externalId("exid")
                .enabled(true)
                .build();

        LoginRequestDto dto = new LoginRequestDto("name", "blablabla");

        when(userRepository.findByUsername(dto.getIdentifier()))
                .thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.authoriseUser(dto))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("Этот аккаунт зарегистрирован через " + user.getAuthProvider() + ". Используйте соответствующую кнопку входа.");

        verify(passwordEncoder, never()).matches(anyString(), anyString());

    }

    @Test
    void authorise_non_enbaled_user_by_email_non_successful_test() {

        UserEntity user = UserEntity.builder()
                .roles(List.of("ROLE_USER"))
                .username("name")
                .email("testEmail@gmai.com")
                .authProvider(AuthProvider.LOCAL)
                .passwordHash("blablabla")
                .externalId("exid")
                .enabled(false)
                .build();

        LoginRequestDto dto = new LoginRequestDto("testEmail@gmai.com", "blablabla");

        when(userRepository.findByEmailAndAuthProvider(dto.getIdentifier(), AuthProvider.LOCAL)).thenReturn(Optional.ofNullable(user));

        assertThatThrownBy(() -> authService.authoriseUser(dto))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("Неверные учетные данные");

    }

    @Test
    void authorise_user_by_username_successful_test() {

        UserEntity user = UserEntity.builder()
                .roles(List.of("ROLE_USER"))
                .username("name")
                .email("testEmail@gmai.com")
                .passwordHash("blablabla")
                .externalId("exid")
                .enabled(true)
                .build();

        LoginRequestDto dto = new LoginRequestDto("name", "blablabla");

        when(userRepository.findByUsername(dto.getIdentifier())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(dto.getPassword(), user.getPasswordHash())).thenReturn(true);
        when(jwtService.generateToken(anyString(), anyList())).thenReturn("fake-access");
        when(refreshTokenService.createRefreshToken(anyString())).thenReturn("fake-refresh");

        AuthResponseDtoWithDetails authoriseUser = authService.authoriseUser(dto);
        verify(userRepository).findByUsername("name");

        assertThat(authoriseUser.getUsername()).isEqualTo("name");
        assertThat(authoriseUser.getUserId()).isEqualTo("exid");
        assertThat(authoriseUser.getRoles()).containsExactly("ROLE_USER");
        assertThat(authoriseUser.getRefreshToken()).isEqualTo("fake-refresh");
        assertThat(authoriseUser.getAccessToken()).isEqualTo("fake-access");

    }

    @Test
    void authorise_user_by_name_non_successful_test() {

        UserEntity user = UserEntity.builder()
                .roles(List.of("ROLE_USER"))
                .username("name")
                .email("testEmail@gmai.com")
                .passwordHash("blablabla")
                .externalId("exid")
                .enabled(true)
                .build();

        LoginRequestDto dto = new LoginRequestDto("name", "blablabla");

        when(userRepository.findByUsername(dto.getIdentifier())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(false);

        assertThatThrownBy(() -> authService.authoriseUser(dto))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("Неверные учетные данные");

    }

    @Test
    void refresh_successful_test() {

        String fakeRefreshToken = "fake-refresh";
        String userId = "123-id";

        UserEntity user = UserEntity.builder()
                .roles(List.of("ROLE_USER"))
                .username("name")
                .email("testEmail@gmai.com")
                .passwordHash("blablabla")
                .externalId(userId)
                .enabled(true)
                .build();

        when(refreshTokenService.validateRefreshToken(fakeRefreshToken)).thenReturn(userId);
        when(userRepository.findByExternalId(userId)).thenReturn(Optional.of(user));
        when(refreshTokenService.createRefreshToken(userId)).thenReturn("new-fake-refresh");
        when(jwtService.generateToken(user.getExternalId(), user.getRoles())).thenReturn("new-access-token");

        AuthResponseDtoWithDetails response = authService.refresh(fakeRefreshToken);

        verify(userRepository).findByExternalId(userId);
        verify(refreshTokenService).validateRefreshToken(fakeRefreshToken);
        verify(refreshTokenService).deleteRefreshToken(fakeRefreshToken);
        verify(refreshTokenService).createRefreshToken(userId);

        assertThat(response.getUsername()).isEqualTo(user.getUsername());
        assertThat(response.getUserId()).isEqualTo(userId);
        assertThat(response.getRoles()).containsExactly("ROLE_USER");
        assertThat(response.getRefreshToken()).isEqualTo("new-fake-refresh");
        assertThat(response.getAccessToken()).isEqualTo("new-access-token");
    }


    @Test
    void refresh_new_payment_role_successful_test() {

        String fakeRefreshToken = "fake-refresh";
        String userId = "123-id";
        String role = PaymentRoleEnum.ROLE_SWAGA_PAYMENT.name();

        List<String> roles = List.of("ROLE_USER", role);

        UserEntity user = UserEntity.builder()
                .roles(List.of("ROLE_USER"))
                .username("name")
                .email("testEmail@gmai.com")
                .passwordHash("blablabla")
                .externalId(userId)
                .enabled(true)
                .build();



        when(refreshTokenService.validateRefreshToken(fakeRefreshToken)).thenReturn(userId);
        when(userRepository.findByExternalId(userId)).thenReturn(Optional.of(user));
        when(refreshTokenService.createRefreshToken(userId)).thenReturn("new-fake-refresh");
        when(entitlementCache.getPaymentRole(user.getExternalId())).thenReturn(role);
        when(jwtService.generateToken(user.getExternalId(), roles)).thenReturn("new-access-token");

        AuthResponseDtoWithDetails response = authService.refresh(fakeRefreshToken);

        verify(userRepository).findByExternalId(userId);
        verify(refreshTokenService).validateRefreshToken(fakeRefreshToken);
        verify(refreshTokenService).deleteRefreshToken(fakeRefreshToken);
        verify(refreshTokenService).createRefreshToken(userId);
        verify(entitlementCache).getPaymentRole(user.getExternalId());

        assertThat(response.getUsername()).isEqualTo(user.getUsername());
        assertThat(response.getUserId()).isEqualTo(userId);
        assertThat(response.getRoles()).containsExactly("ROLE_USER", role);
        assertThat(response.getRefreshToken()).isEqualTo("new-fake-refresh");
        assertThat(response.getAccessToken()).isEqualTo("new-access-token");
    }

    @Test
    void refresh_non_successful_test() {
        String fakeRefreshToken = "fake-refresh";

        when(refreshTokenService.validateRefreshToken(fakeRefreshToken)).thenReturn(null);

        assertThatThrownBy(() -> authService.refresh(fakeRefreshToken))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("Invalid refresh token");

        verify(userRepository, never()).findByExternalId(anyString());
        verify(refreshTokenService, never()).deleteRefreshToken(anyString());
        verify(refreshTokenService, never()).createRefreshToken(anyString());
    }

    @Test
    void create_conclusion_user() {
        String fakeUserId = "fake-user-id";

        UserEntity user = UserEntity.builder()
                .roles(List.of("ROLE_USER"))
                .username("name")
                .passwordHash("blablabla")
                .externalId(fakeUserId)
                .authProvider(AuthProvider.LOCAL)
                .enabled(false)
                .build();

        ConUserDto dto = ConUserDto.builder()
                .email("test-for-new-user@gmail.com")
                .login("b0cka")
                .password("password")
                .build();

        when(userRepository.existsByEmail(dto.getEmail())).thenReturn(false);
        when(userRepository.findByExternalId(fakeUserId)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode(dto.getPassword())).thenReturn("hashed-password");
        when(jwtService.generateToken(anyString(), anyList())).thenReturn("fake-access");
        when(refreshTokenService.createRefreshToken(anyString())).thenReturn("fake-refresh");

        try (MockedStatic<UUID> uuidControl = mockStatic(UUID.class)) {
            UUID fakeUuid = mock(UUID.class);
            when(fakeUuid.toString()).thenReturn("мой-уникальный-uuid-для-почты");
            uuidControl.when(UUID::randomUUID).thenReturn(fakeUuid);

            AuthResponseDtoWithDetails response = authService.createConUser(dto);

            ArgumentCaptor<UserEntity> userCaptor = ArgumentCaptor.forClass(UserEntity.class);
            verify(userRepository, times(1)).save(userCaptor.capture());

            UserEntity savedUser = userCaptor.getValue();
            assertThat(savedUser.getEmail()).isEqualTo(dto.getEmail());
            assertThat(savedUser.getUsername()).isEqualTo(dto.getLogin());
            assertThat(savedUser.getPasswordHash()).isEqualTo("hashed-password");

            ArgumentCaptor<EmailRequest> emailCaptor = ArgumentCaptor.forClass(EmailRequest.class);
            verify(mailService).sendEmail(emailCaptor.capture());

            EmailRequest capturedEmail = emailCaptor.getValue();
            assertThat(capturedEmail.to()).isEqualTo(dto.getEmail());
            assertThat(capturedEmail.subject()).isEqualTo("VERIFY");
            assertThat(capturedEmail.text()).contains("мой-уникальный-uuid-для-почты");

            assertThat(response.getAccessToken()).isEqualTo("fake-access");
        }
    }

    @Test
    void verify_email_successful_test() {
        String fakeVerificationToken = "fake-token";
        String fakeUserId = "fake-user-id";
        UserEntity user = UserEntity.builder()
                .roles(List.of("ROLE_USER"))
                .username("name")
                .passwordHash("blablabla")
                .email("test@gmail.com")
                .externalId(fakeUserId)
                .enabled(false)
                .build();

        when(emailVerify.getUserId(fakeVerificationToken)).thenReturn(fakeUserId);
        when(userRepository.findByExternalId(fakeUserId)).thenReturn(Optional.of(user));
        when(jwtService.generateToken(anyString(), anyList())).thenReturn("fake-access");
        when(refreshTokenService.createRefreshToken(anyString())).thenReturn("fake-refresh");

        AuthResponseDtoWithDetails authResponseDtoWithDetails = authService.verifyEmail(fakeVerificationToken);

        ArgumentCaptor<UserEntity> userCaptor = ArgumentCaptor.forClass(UserEntity.class);

        verify(userRepository).save(userCaptor.capture());
        verify(emailVerify).deleteToken(fakeVerificationToken);
        UserEntity userEntity = userCaptor.getValue();

        assertThat(userEntity.getPasswordHash()).isEqualTo(user.getPasswordHash());
        assertThat(userEntity.getEmail()).isEqualTo(user.getEmail());
        assertThat(userEntity.getRoles()).contains("ROLE_CONUSER");
        assertThat(userEntity.getUsername()).isEqualTo(authResponseDtoWithDetails.getUsername());
        assertThat(userEntity.isEnabled()).isTrue();
        assertThat(authResponseDtoWithDetails.getAccessToken()).isEqualTo("fake-access");
        assertThat(authResponseDtoWithDetails.getRefreshToken()).isEqualTo("fake-refresh");

    }

    @Test
    void verify_email_non_successful_test() {
        String fakeVerificationToken = "fake-token";

        when(emailVerify.getUserId(fakeVerificationToken)).thenReturn(null);

        assertThatThrownBy(() -> authService.verifyEmail(fakeVerificationToken))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("Invalid or expired token");

        verify(userRepository, never()).findByExternalId(anyString());
        verify(emailVerify, never()).deleteToken(anyString());
        verify(userRepository, never()).save(any());
    }


}