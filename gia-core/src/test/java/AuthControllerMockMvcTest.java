import com.B0cka.ege.component.security.SecurityConfig;
import com.B0cka.ege.controller.AuthController;
import com.B0cka.ege.dto.AuthResponseDtoWIthDet;
import com.B0cka.ege.service.AuthService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AuthControllerMockMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AuthService authService;

    @Test
    void registerGuest_shouldReturn200AndSetCookie() throws Exception {
        AuthResponseDtoWIthDet dto = AuthResponseDtoWIthDet.builder()
                .userId("123")
                .accessToken("access")
                .refreshToken("refresh")
                .username("user")
                .build();

        when(authService.registerGuest()).thenReturn(dto);

        mockMvc.perform(post("/api/auth/guest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("123"))
                .andExpect(jsonPath("$.accessToken").value("access"))
                .andExpect(cookie().exists("refreshToken"))
                .andExpect(cookie().value("refreshToken", "refresh"));
    }

    @Test
    void authorise_shouldReturn200AndCookie() throws Exception {

        AuthResponseDtoWIthDet dto = AuthResponseDtoWIthDet.builder()
                .userId("123")
                .accessToken("access")
                .refreshToken("refresh")
                .username("login")
                .build();

        when(authService.authoriseUser(any())).thenReturn(dto);

        mockMvc.perform(post("/api/auth/authorise")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                        {
                          "email": "test@mail.com",
                          "login": "login",
                          "password": "12345"
                        }
                    """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("access"))
                .andExpect(cookie().exists("refreshToken"));
    }

    @Test
    void refresh_shouldReturnNewAccessAndNewCookie() throws Exception {

        AuthResponseDtoWIthDet dto = AuthResponseDtoWIthDet.builder()
                .userId("123")
                .username("login")
                .accessToken("newAccess")
                .refreshToken("newRefresh")
                .build();

        when(authService.refresh("oldRefresh")).thenReturn(dto);

        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(new Cookie("refreshToken", "oldRefresh")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("newAccess"))
                .andExpect(cookie().value("refreshToken", "newRefresh"));
    }

    @Test
    void logout_shouldClearCookie() throws Exception {

        mockMvc.perform(post("/api/auth/logout")
                        .cookie(new Cookie("refreshToken", "oldRefresh")))
                .andExpect(status().isOk())
                .andExpect(cookie().maxAge("refreshToken", 0));
    }
    @Test
    void shouldReturn401ForUnauthorized() throws Exception {
        mockMvc.perform(get("/api/protected"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
    }
}