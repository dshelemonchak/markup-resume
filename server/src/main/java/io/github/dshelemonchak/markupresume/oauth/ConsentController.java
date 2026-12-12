package io.github.dshelemonchak.markupresume.oauth;

import io.github.dshelemonchak.markupresume.user.CurrentUser;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The consent page SAS redirects to from GET /oauth/authorize; its form posts the answer back there. Allow sends the
 * scope, Deny sends none, which SAS takes as access_denied.
 */
@RestController
class ConsentController {

    private static final OAuth2TokenType STATE = new OAuth2TokenType(OAuth2ParameterNames.STATE);

    private final RegisteredClientRepository registeredClientRepository;
    private final OAuth2AuthorizationService authorizationService;

    ConsentController(
            RegisteredClientRepository registeredClientRepository, OAuth2AuthorizationService authorizationService) {
        this.registeredClientRepository = registeredClientRepository;
        this.authorizationService = authorizationService;
    }

    @GetMapping("/oauth/consent")
    ResponseEntity<String> consent(
            @RequestParam(OAuth2ParameterNames.CLIENT_ID) String clientId,
            @RequestParam(OAuth2ParameterNames.STATE) String state,
            @AuthenticationPrincipal CurrentUser user) {
        RegisteredClient client = registeredClientRepository.findByClientId(clientId);
        OAuth2Authorization authorization = authorizationService.findByToken(state, STATE);
        if (client == null
                || authorization == null
                || !authorization.getRegisteredClientId().equals(client.getId())
                || !authorization.getPrincipalName().equals(user.id().toString())) {
            return OAuthPages.error("This request has ended. Start connecting again from your MCP client.");
        }
        OAuth2AuthorizationRequest request = authorization.getAttribute(OAuth2AuthorizationRequest.class.getName());
        // Without a client_name the client is named by its id, which says nothing to the user.
        String clientName = client.getClientName().equals(client.getId()) ? "An MCP client" : client.getClientName();
        return OAuthPages.consent(clientName, user.name(), request.getRedirectUri(), clientId, state);
    }
}
