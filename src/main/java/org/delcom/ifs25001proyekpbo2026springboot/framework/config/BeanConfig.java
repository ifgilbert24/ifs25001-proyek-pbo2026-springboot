package org.delcom.ifs25001proyekpbo2026springboot.framework.config;

import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AiConfigStore;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AiGateway;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AiGrader;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AssignmentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AuditLogRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.CourseRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.EnrollmentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.FileStorage;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.LecturerRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.MaterialRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.PasswordHasher;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.RememberMeTokenCleaner;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.ScheduleRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.StudentRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.StudySuggestionAi;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.StudySuggestionRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.SubmissionRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.TransactionRunner;
import org.delcom.ifs25001proyekpbo2026springboot.domain.port.UserRepository;
import org.delcom.ifs25001proyekpbo2026springboot.domain.service.CourseAccessPolicy;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.AcademicAssistantUseCase;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.AiSettingsUseCase;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.AuthUseCase;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.ClassroomUseCase;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.DashboardUseCase;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.EnrollmentUseCase;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.GradingUseCase;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.MasterDataUseCase;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.ProfileUseCase;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.StudySuggestionUseCase;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.UserAdminUseCase;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
@EnableConfigurationProperties(SatiProperties.class)
public class BeanConfig {

    @Bean
    public AuthUseCase authUseCase(
            UserRepository userRepository,
            StudentRepository studentRepository,
            LecturerRepository lecturerRepository,
            AuditLogRepository auditLogRepository,
            PasswordHasher passwordHasher,
            TransactionRunner transactionRunner
    ) {
        return new AuthUseCase(
                userRepository, studentRepository, lecturerRepository,
                auditLogRepository, passwordHasher, transactionRunner
        );
    }

    @Bean
    public UserAdminUseCase userAdminUseCase(
            UserRepository userRepository,
            AuditLogRepository auditLogRepository,
            PasswordHasher passwordHasher,
            RememberMeTokenCleaner rememberMeTokenCleaner
    ) {
        return new UserAdminUseCase(userRepository, auditLogRepository, passwordHasher, rememberMeTokenCleaner);
    }

    @Bean
    public ProfileUseCase profileUseCase(
            UserRepository userRepository,
            StudentRepository studentRepository,
            LecturerRepository lecturerRepository,
            FileStorage fileStorage
    ) {
        return new ProfileUseCase(userRepository, studentRepository, lecturerRepository, fileStorage);
    }

    @Bean
    public MasterDataUseCase masterDataUseCase(
            UserRepository userRepository,
            StudentRepository studentRepository,
            LecturerRepository lecturerRepository,
            CourseRepository courseRepository,
            ScheduleRepository scheduleRepository,
            EnrollmentRepository enrollmentRepository,
            AuditLogRepository auditLogRepository,
            PasswordHasher passwordHasher,
            TransactionRunner transactionRunner
    ) {
        return new MasterDataUseCase(
                new MasterDataUseCase.MasterStores(
                        userRepository, studentRepository, lecturerRepository,
                        courseRepository, scheduleRepository
                ),
                new MasterDataUseCase.MasterServices(
                        enrollmentRepository, auditLogRepository, passwordHasher, transactionRunner
                )
        );
    }

    @Bean
    public CourseAccessPolicy courseAccessPolicy(
            CourseRepository courseRepository,
            EnrollmentRepository enrollmentRepository
    ) {
        return new CourseAccessPolicy(courseRepository, enrollmentRepository);
    }

    @Bean
    public EnrollmentUseCase enrollmentUseCase(
            EnrollmentRepository enrollmentRepository,
            CourseRepository courseRepository,
            ScheduleRepository scheduleRepository,
            UserRepository userRepository,
            AuditLogRepository auditLogRepository,
            TransactionRunner transactionRunner
    ) {
        return new EnrollmentUseCase(
                enrollmentRepository, courseRepository, scheduleRepository,
                userRepository, auditLogRepository, transactionRunner
        );
    }

    @Bean(destroyMethod = "shutdown")
    public ThreadPoolTaskExecutor aiExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("sati-ai-");
        executor.initialize();
        return executor;
    }

    @Bean
    public ClassroomUseCase classroomUseCase(
            CourseAccessPolicy courseAccessPolicy,
            MaterialRepository materialRepository,
            AssignmentRepository assignmentRepository,
            SubmissionRepository submissionRepository,
            EnrollmentRepository enrollmentRepository,
            StudentRepository studentRepository,
            UserRepository userRepository,
            FileStorage fileStorage,
            AiGrader aiGrader,
            AuditLogRepository auditLogRepository,
            @Qualifier("aiExecutor") Executor aiExecutor,
            TransactionRunner transactionRunner
    ) {
        return new ClassroomUseCase(
                new ClassroomUseCase.CourseStores(
                        materialRepository, assignmentRepository, submissionRepository,
                        enrollmentRepository, studentRepository, userRepository
                ),
                new ClassroomUseCase.ClassroomServices(
                        courseAccessPolicy, fileStorage, aiGrader,
                        auditLogRepository, aiExecutor, transactionRunner
                )
        );
    }

    @Bean
    public StudySuggestionUseCase studySuggestionUseCase(
            CourseAccessPolicy courseAccessPolicy,
            MaterialRepository materialRepository,
            AssignmentRepository assignmentRepository,
            EnrollmentRepository enrollmentRepository,
            StudySuggestionRepository studySuggestionRepository,
            StudySuggestionAi studySuggestionAi,
            AuditLogRepository auditLogRepository,
            @Qualifier("aiExecutor") Executor aiExecutor
    ) {
        return new StudySuggestionUseCase(
                new StudySuggestionUseCase.SuggestionStores(
                        materialRepository, assignmentRepository, enrollmentRepository, studySuggestionRepository
                ),
                new StudySuggestionUseCase.SuggestionServices(
                        courseAccessPolicy, studySuggestionAi, auditLogRepository, aiExecutor
                )
        );
    }

    @Bean
    public GradingUseCase gradingUseCase(
            EnrollmentRepository enrollmentRepository,
            CourseRepository courseRepository,
            StudentRepository studentRepository,
            UserRepository userRepository,
            AuditLogRepository auditLogRepository,
            CourseAccessPolicy courseAccessPolicy,
            ClassroomUseCase classroomUseCase
    ) {
        return new GradingUseCase(
                enrollmentRepository, courseRepository, studentRepository,
                userRepository, auditLogRepository, courseAccessPolicy,
                classroomUseCase::assignmentAverage
        );
    }

    @Bean
    public DashboardUseCase dashboardUseCase(
            UserRepository userRepository,
            StudentRepository studentRepository,
            LecturerRepository lecturerRepository,
            CourseRepository courseRepository,
            ScheduleRepository scheduleRepository,
            EnrollmentRepository enrollmentRepository,
            MaterialRepository materialRepository,
            AssignmentRepository assignmentRepository,
            SubmissionRepository submissionRepository,
            AuditLogRepository auditLogRepository
    ) {
        return new DashboardUseCase(
                new DashboardUseCase.AcademicStores(
                        userRepository, studentRepository, lecturerRepository, courseRepository, scheduleRepository
                ),
                new DashboardUseCase.ActivityStores(
                        enrollmentRepository, materialRepository, assignmentRepository, submissionRepository, auditLogRepository
                )
        );
    }

    @Bean
    public AiSettingsUseCase aiSettingsUseCase(
            AiGateway aiGateway,
            AuditLogRepository auditLogRepository,
            AiConfigStore aiConfigStore
    ) {
        return new AiSettingsUseCase(aiGateway, auditLogRepository, aiConfigStore);
    }

    @Bean
    public AcademicAssistantUseCase academicAssistantUseCase(
            DashboardUseCase dashboardUseCase,
            AuditLogRepository auditLogRepository,
            AiGateway aiGateway,
            SatiProperties properties
    ) {
        return new AcademicAssistantUseCase(
                dashboardUseCase, auditLogRepository, aiGateway, properties::isAiConfigured
        );
    }
}
