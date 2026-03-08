//import com.B0cka.ege.component.EmailVerify;
//import com.B0cka.ege.component.security.JwtService;
//import com.B0cka.ege.component.security.RefreshTokenService;
//import com.B0cka.ege.dto.AuthResponseDto;
//import com.B0cka.ege.dto.AuthResponseDtoWIthDet;
//import com.B0cka.ege.dto.ConUserDto;
//import com.B0cka.ege.entity.UserEntity;
//import com.B0cka.ege.repository.UserRepository;
//import com.B0cka.ege.service.MailService;
//import com.B0cka.ege.service.impl.AuthServiceImpl;
//import org.junit.jupiter.api.Test;
//import org.junit.jupiter.api.extension.ExtendWith;
//import org.mockito.InjectMocks;
//import org.mockito.Mock;
//import org.mockito.junit.jupiter.MockitoExtension;
//import org.springframework.security.core.Authentication;
//import org.springframework.security.core.context.SecurityContext;
//import org.springframework.security.core.context.SecurityContextHolder;
//import org.springframework.security.crypto.password.PasswordEncoder;
//
//import java.util.List;
//import java.util.Optional;
//
//import static org.junit.jupiter.api.Assertions.assertEquals;
//import static org.junit.jupiter.api.Assertions.assertNotNull;
//import static org.mockito.ArgumentMatchers.any;
//import static org.mockito.Mockito.*;
//
//@ExtendWith(MockitoExtension.class)
//class AuthServiceImplTest {
//
//    @Mock
//    private UserRepository userRepository;
//
//    @Mock
//    private PasswordEncoder passwordEncoder;
//
//    @Mock
//    private JwtService jwtService;
//
//    @Mock
//    private RefreshTokenService refreshTokenService;
//
//    @Mock
//    private EmailVerify emailVerify;
//
//    @Mock
//    private MailService mailService;
//
//    @InjectMocks
//    private AuthServiceImpl authService;
//
//    @Test
//    void registerGuest_shouldCreateUserAndReturnTokens() {
//
//        when(passwordEncoder.encode(any())).thenReturn("hashed");
//        when(jwtService.generateToken(any(), any())).thenReturn("access-token");
//        when(refreshTokenService.createRefreshToken(any())).thenReturn("refresh-token");
//
//        AuthResponseDtoWIthDet response = authService.registerGuest();
//
//        assertNotNull(response);
//        assertEquals("access-token", response.getAccessToken());
//        assertEquals("refresh-token", response.getRefreshToken());
//
//        verify(userRepository, times(1)).save(any(UserEntity.class));
//    }
//
//    @Test
//    void createConUser_shouldUpdateUserAndSendVerification() {
//
//        UserEntity user = UserEntity.builder()
//                .externalId("123")
//                .roles(List.of("ROLE_USER"))
//                .build();
//
//        SecurityContext securityContext = mock(SecurityContext.class);
//        Authentication authentication = mock(Authentication.class);
//
//        when(authentication.getPrincipal()).thenReturn("123");
//        when(securityContext.getAuthentication()).thenReturn(authentication);
//        SecurityContextHolder.setContext(securityContext);
//
//        when(userRepository.findByExternalId("123"))
//                .thenReturn(Optional.of(user));
//
//        when(passwordEncoder.encode(any())).thenReturn("hashed");
//        when(jwtService.generateToken(any(), any())).thenReturn("access");
//        when(refreshTokenService.createRefreshToken(any())).thenReturn("refresh");
//
//        ConUserDto dto = new ConUserDto("mail@test.com", "newLogin", "12345");
//
//        AuthResponseDtoWIthDet response = authService.createConUser(dto);
//
//        assertEquals("mail@test.com", user.getEmail());
//        assertEquals("newLogin", user.getUsername());
//
//        verify(emailVerify).saveToken(any(), eq("123"));
//        verify(mailService).sendEmail(any());
//    }
//
//    @Test
//    void refresh_shouldReturnNewAccessToken() {
//
//        UserEntity user = UserEntity.builder()
//                .externalId("123")
//                .username("test")
//                .roles(List.of("ROLE_USER"))
//                .build();
//
//        when(refreshTokenService.validateRefreshToken("refresh"))
//                .thenReturn("123");
//
//        when(userRepository.findByExternalId("123"))
//                .thenReturn(Optional.of(user));
//
//        when(jwtService.generateToken(any(), any()))
//                .thenReturn("new-access");
//
//        AuthResponseDto response = authService.refresh("refresh");
//
//        assertEquals("new-access", response.getBEARER_TOKEN());
//    }
//
//    @Test
//    void logout_shouldDeleteRefreshToken() {
//
//        authService.logout("refresh-token");
//
//        verify(refreshTokenService).deleteRefreshToken("refresh-token");
//    }
//}
