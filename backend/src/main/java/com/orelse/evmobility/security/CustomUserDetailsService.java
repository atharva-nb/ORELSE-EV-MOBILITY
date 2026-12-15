package com.orelse.evmobility.security;

import com.orelse.evmobility.modules.auth.entity.User;
import com.orelse.evmobility.modules.auth.repository.UserFleetAccessRepository;
import com.orelse.evmobility.modules.auth.repository.UserRepository;
import com.orelse.evmobility.modules.auth.repository.UserSiteAccessRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;
    private final UserSiteAccessRepository userSiteAccessRepository;
    private final UserFleetAccessRepository userFleetAccessRepository;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        User user = userRepository.findByEmail(email.toLowerCase().trim())
                .orElseThrow(() -> new UsernameNotFoundException("User not found with email: " + email));
        return buildPrincipal(user);
    }

    @Transactional(readOnly = true)
    public UserDetails loadUserById(UUID id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new UsernameNotFoundException("User not found with id: " + id));
        return buildPrincipal(user);
    }

    private UserPrincipal buildPrincipal(User user) {
        Set<UUID> siteIds = userSiteAccessRepository.findSiteIdsByUserId(user.getId());
        Set<UUID> fleetIds = userFleetAccessRepository.findFleetIdsByUserId(user.getId());
        return UserPrincipal.create(user, siteIds, fleetIds);
    }
}
