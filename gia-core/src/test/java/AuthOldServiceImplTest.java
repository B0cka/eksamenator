//import com.B0cka.ege.component.security.EmailVerify;
//import com.B0cka.ege.component.security.JwtService;
//import com.B0cka.ege.component.security.RefreshTokenService;
//import com.B0cka.ege.dto.response.AuthResponseDto;
//import com.B0cka.ege.dto.AuthResponseDtoWIthDet;
//import com.B0cka.ege.dto.request.user.ConUserDto;
//import com.B0cka.ege.entity.UserEntity;
//import com.B0cka.ege.ex.UnauthorizedException;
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
//import java.util.ArrayList;
//import java.util.List;
//import java.util.Optional;
//
//import static org.junit.jupiter.api.Assertions.*;
//import static org.mockito.ArgumentMatchers.any;
//import static org.mockito.Mockito.*;
//
//
//@ExtendWith(MockitoExtension.class)
//public class AuthOldServiceImplTest {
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
//
//    @Test
//    void authoriseUser_shouldReturnTokens_whenCredentialsValid() {
//
//        ConUserDto dto = new ConUserDto("test@mail.com", "login", "12345");
//
//        UserEntity user = UserEntity.builder()
//                .externalId("1")
//                .username("login")
//                .passwordHash("hashed")
//                .roles(List.of("ROLE_USER"))
//                .build();
//
//        when(userRepository.findByUsername("login"))
//                .thenReturn(Optional.of(user));
//
//        when(passwordEncoder.matches("12345", "hashed"))
//                .thenReturn(true);
//
//        when(jwtService.generateToken(any(), any()))
//                .thenReturn("access");
//
//        when(refreshTokenService.createRefreshToken(any()))
//                .thenReturn("refresh");
//
//        AuthResponseDtoWIthDet response = authService.authoriseUser(dto);
//
//        assertEquals("access", response.getAccessToken());
//        assertEquals("refresh", response.getRefreshToken());
//    }
//
//    @Test
//    void authoriseUser_shouldThrowUnauthorized_whenPasswordWrong() {
//
//        ConUserDto dto = new ConUserDto("test@mail.com", "login", "wrong");
//
//        UserEntity user = UserEntity.builder()
//                .username("login")
//                .passwordHash("hashed")
//                .build();
//
//        when(userRepository.findByUsername("login"))
//                .thenReturn(Optional.of(user));
//
//        when(passwordEncoder.matches("wrong", "hashed"))
//                .thenReturn(false);
//
//        assertThrows(UnauthorizedException.class,
//                () -> authService.authoriseUser(dto));
//    }
//
//    @Test
//    void verifyEmail_shouldAddRoleAndEnableUser() {
//
//        UserEntity user = UserEntity.builder()
//                .externalId("1")
//                .roles(new ArrayList<>(List.of("ROLE_USER")))
//                .enabled(false)
//                .build();
//
//        when(emailVerify.getUserId("token"))
//                .thenReturn("1");
//
//        when(userRepository.findByExternalId("1"))
//                .thenReturn(Optional.of(user));
//
//        when(jwtService.generateToken(any(), any()))
//                .thenReturn("access");
//
//        when(refreshTokenService.createRefreshToken(any()))
//                .thenReturn("refresh");
//
//        AuthResponseDtoWIthDet response = authService.verifyEmail("token");
//
//        assertTrue(user.getRoles().contains("ROLE_CONUSER"));
//        assertTrue(user.isEnabled());
//
//        verify(emailVerify).deleteToken("token");
//    }
//
//    @Test
//    void refresh_shouldRotateRefreshToken() {
//
//        UserEntity user = UserEntity.builder()
//                .externalId("1")
//                .username("login")
//                .roles(List.of("ROLE_USER"))
//                .build();
//
//        when(refreshTokenService.validateRefreshToken("old"))
//                .thenReturn("1");
//
//        when(userRepository.findByExternalId("1"))
//                .thenReturn(Optional.of(user));
//
//        when(jwtService.generateToken(any(), any()))
//                .thenReturn("newAccess");
//
//        when(refreshTokenService.createRefreshToken("1"))
//                .thenReturn("newRefresh");
//
//        AuthResponseDtoWIthDet response = authService.refresh("old");
//
//        verify(refreshTokenService).deleteRefreshToken("old");
//
//        assertEquals("newAccess", response.getAccessToken());
//        assertEquals("newRefresh", response.getRefreshToken());
//    }
//}
