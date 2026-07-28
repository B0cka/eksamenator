package service;


import com.B0cka.ege.component.security.CredentialGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class VkOAuthServiceImplTests {

    @Test
    void build_Authorization_Url_successful_test(){

        try(
                MockedStatic<UUID> uuidControl = mockStatic(UUID.class);
            MockedStatic<CredentialGenerator> credGen = mockStatic(CredentialGenerator.class)){

            UUID fakeUuid = mock(UUID.class);
            when(fakeUuid.toString()).thenReturn("мой-уникальный-id");
            uuidControl.when(UUID::randomUUID).thenReturn(fakeUuid);

            credGen.when(() -> CredentialGenerator.generateRandomString(64)).thenReturn("12345678");



        }

    }



}
