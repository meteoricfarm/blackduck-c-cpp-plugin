package io.jenkins.plugins.blackduckcpp;

// [추가된 Import] Credential 및 파일 조작 관련 클래스들
import com.cloudbees.plugins.credentials.CredentialsProvider;
import com.cloudbees.plugins.credentials.CredentialsScope;
import com.cloudbees.plugins.credentials.domains.Domain;
import hudson.FilePath;
import hudson.Functions;
import hudson.util.Secret;
import org.jenkinsci.plugins.plaincredentials.impl.StringCredentialsImpl;
import java.io.File;

// 기존 Import
import hudson.model.FreeStyleBuild;
import hudson.model.FreeStyleProject;
import hudson.model.Result;
import org.junit.Rule;
import org.junit.Test;
import org.jvnet.hudson.test.JenkinsRule;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class BlackDuckScannerTest {

    @Rule
    public JenkinsRule j = new JenkinsRule();

    /**
     * 시나리오 1: 설정값 왕복 테스트 (Configuration Round-Trip)
     */
    @Test
    public void testConfigRoundTrip() throws Exception {
        FreeStyleProject project = j.createFreeStyleProject();
        
        BlackDuckCppScanner builder = new BlackDuckCppScanner(
            "MyProject", 
            "1.0.0", 
            "cred-id-123", 
            "./build"
        );
        builder.setBuildCommand("make all");
        builder.setVerbose(true);

        project.getBuildersList().add(builder);
        
        project = j.configRoundtrip(project);

        BlackDuckCppScanner after = project.getBuildersList().get(BlackDuckCppScanner.class);
        assertNotNull("저장 후 빌더가 존재해야 합니다.", after);
        assertEquals("프로젝트 이름이 유지되어야 합니다.", "MyProject", after.getProjectName());
        assertEquals("프로젝트 버전이 유지되어야 합니다.", "1.0.0", after.getProjectVersion());
        assertEquals("빌드 명령어가 유지되어야 합니다.", "make all", after.getBuildCommand());
        assertTrue("Verbose 옵션이 true여야 합니다.", after.isVerbose());
    }

    /**
     * 시나리오 2: 실패 로그 검증 테스트 (설정 누락 시)
     */
    @Test
    public void testBuildExecutionLogs() throws Exception {
        FreeStyleProject project = j.createFreeStyleProject();
        BlackDuckCppScanner builder = new BlackDuckCppScanner(
            "TestProject", 
            "2.0", 
            "dummy-cred", 
            "."
        );
        
        project.getBuildersList().add(builder);

        // Credential 없음 -> 실패(FAILURE) 예상
        FreeStyleBuild build = j.buildAndAssertStatus(Result.FAILURE, project);

        String log = build.getLog();
        boolean expectedErrorFound = log.contains("선택한 Credential을 찾을 수 없습니다") || 
                                     log.contains("Global configuration") ||
                                     log.contains("Black Duck API Token credential을 선택하세요") ||
                                     log.contains("Black Duck 서버 URL을 시스템 설정에서 먼저 구성하세요");
                                    
        assertTrue("예상된 에러 메시지(URL 설정 누락 등)가 로그에 있어야 합니다. 실제 로그:\n" + log, expectedErrorFound);
    }

    /**
     * [신규 추가] 시나리오 3: 실제 실행 파일 호출 검증 (Mocking)
     * 가짜 스크립트를 생성하여 Runner가 이를 실제로 실행하고,
     * 정상 종료(Exit Code 0)를 처리하는지 확인합니다.
     */
    /**
     * [수정됨] 시나리오 3: 실제 실행 파일 호출 검증 (Mocking)
     */
    @Test
    public void testEndToEndExecution() throws Exception {
        // 1. 가짜(Mock) 실행 파일 생성
        boolean isWindows = Functions.isWindows();
        String scriptName = isWindows ? "blackduck-mock.bat" : "blackduck-mock.sh";
        
        // 스크립트가 인자를 echo 하면 비밀 토큰이 누설되므로, 
        // 단순히 "실행됨" 메시지만 출력하도록 변경
        String scriptContent = isWindows 
            ? "@echo off\r\necho [MOCK] EXECUTION SUCCESSFUL" 
            : "#!/bin/sh\necho \"[MOCK] EXECUTION SUCCESSFUL\"";

        FilePath root = j.jenkins.getRootPath();
        FilePath script = root.child(scriptName);
        script.write(scriptContent, "UTF-8");
        
        if (!isWindows) {
            script.chmod(0755);
        }

        // 2. 전역 설정(Global Config)에 가짜 파일 경로 등록
        GlobalConfig globalConfig = GlobalConfig.get();
        globalConfig.setExecutablePath(script.getRemote());
        globalConfig.setBlackduckUrl("https://fake-blackduck.com");
        globalConfig.save();

        // 3. 테스트용 Credential 생성 및 등록
        String testCredId = "test-token-id";
        StringCredentialsImpl cred = new StringCredentialsImpl(
            CredentialsScope.GLOBAL, 
            testCredId, 
            "Test Description", 
            Secret.fromString("MY_SECRET_TOKEN")
        );
        CredentialsProvider.lookupStores(j.jenkins).iterator().next()
            .addCredentials(Domain.global(), cred);

        // 4. 프리스타일 프로젝트 구성
        FreeStyleProject project = j.createFreeStyleProject();
        BlackDuckCppScanner scanner = new BlackDuckCppScanner(
            "TestProject",
            "1.0.0",
            testCredId,
            "."
        );
        scanner.setBuildCommand("make all");
        project.getBuildersList().add(scanner);

        // 5. 빌드 실행 (SUCCESS 기대)
        FreeStyleBuild build = j.buildAndAssertStatus(Result.SUCCESS, project);

        // 6. 로그 검증
        String log = build.getLog();
        
        // (A) Runner가 출력한 로그 확인
        assertTrue("Runner가 명령어를 실행하기 전 로그를 남겨야 함", 
            log.contains("[BlackDuck C/C++] Executing command:"));
        
        // (B) 파라미터 전달 확인 (수정됨: 따옴표 제거)
        // Jenkins는 공백이 없는 단순 문자열에는 따옴표를 붙이지 않습니다.
        assertTrue("프로젝트 이름이 인자로 전달되어야 함", log.contains("--project_name TestProject"));
        
        // (C) 보안 마스킹 확인
        // "MY_SECRET_TOKEN"은 로그에 절대 없어야 함
        assertTrue("API 토큰이 평문으로 노출되지 않아야 함", !log.contains("MY_SECRET_TOKEN"));
        // "****" (마스킹 된 문자)가 로그에 있어야 함 (API 토큰 부분)
        assertTrue("API 토큰이 마스킹(****) 처리되어 로그에 남아야 함", log.contains("****"));

        // (D) 가짜 스크립트 실행 확인
        assertTrue("가짜 스크립트가 정상적으로 실행되고 종료되어야 함", 
            log.contains("[MOCK] EXECUTION SUCCESSFUL"));
    }
}