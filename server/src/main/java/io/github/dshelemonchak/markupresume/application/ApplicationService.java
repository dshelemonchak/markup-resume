package io.github.dshelemonchak.markupresume.application;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ApplicationService {

    private final ApplicationRepository applicationRepository;

    ApplicationService(ApplicationRepository applicationRepository) {
        this.applicationRepository = applicationRepository;
    }

    List<ApplicationRow> list(UUID ownerId) {
        return applicationRepository.listRowsByOwnerId(ownerId);
    }
}
