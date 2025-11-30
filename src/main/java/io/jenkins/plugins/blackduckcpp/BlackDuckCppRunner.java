package io.jenkins.plugins.blackduckcpp;

import hudson.AbortException;
import hudson.EnvVars;
import hudson.FilePath;
import hudson.Launcher;
import hudson.Util;
import hudson.model.Run;
import hudson.model.TaskListener;
import hudson.util.ArgumentListBuilder;
import edu.umd.cs.findbugs.annotations.NonNull;
import java.io.IOException;

/**
 * 실제로 blackduck-c-cpp 명령어를 조합하고 실행하는 역할을 담당하는 클래스입니다.
 * UI(Scanner)와 실행 로직을 분리하기 위해 존재합니다.
 */
public class BlackDuckCppRunner {

    private final BlackDuckCppScanner scanner;
    private final GlobalConfig globalConfig;

    public BlackDuckCppRunner(BlackDuckCppScanner scanner, GlobalConfig globalConfig) {
        this.scanner = scanner;
        this.globalConfig = globalConfig;
    }

    public void run(@NonNull Run<?, ?> run, @NonNull FilePath workspace, @NonNull Launcher launcher, @NonNull TaskListener listener) 
            throws IOException, InterruptedException {
        
        EnvVars env = run.getEnvironment(listener);
        
        // 1. 실행 파일 경로 결정
        String executable = Util.fixEmptyAndTrim(globalConfig.getExecutablePath());
        if (executable != null) {
            executable = env.expand(executable);
        } else {
            executable = "blackduck-c-cpp"; // 기본값
        }

        // 2. Black Duck URL 확인
        String blackduckUrl = Util.fixEmptyAndTrim(globalConfig.getBlackduckUrl());
        if (blackduckUrl == null) {
            throw new AbortException("Black Duck 서버 URL을 시스템 설정에서 먼저 구성하세요.");
        }
        blackduckUrl = env.expand(blackduckUrl);

        // 3. 명령어 구성 (ArgumentListBuilder)
        ArgumentListBuilder args = new ArgumentListBuilder();
        args.add(executable);

        // 필수 파라미터
        addArg(args, "--project_name", scanner.getProjectName(), env);
        addArg(args, "--project_version", scanner.getProjectVersion(), env);
        addArg(args, "--build_dir", scanner.getBuildDirectory(), env);
        addArg(args, "--bd_url", blackduckUrl, env);
        
        // API Token (마스킹 처리)
        args.add("--api_token");
        args.addMasked(scanner.resolveApiToken(run));

        // 선택적 파라미터
        addArg(args, "--build_cmd", scanner.getBuildCommand(), env);
        addArg(args, "--codelocation_name", scanner.getCodeLocationName(), env);
        addArg(args, "--config", scanner.getConfigFilePath(), env);
        addArg(args, "--output_dir", scanner.getOutputDirectory(), env);

        if (scanner.isSkipBuild()) {
            args.add("--skip_build");
            args.add("true");
        }
        if (scanner.isVerbose()) {
            args.add("--verbose");
            args.add("true");
        }
        if (scanner.isInsecureSsl()) {
            args.add("--insecure");
            args.add("true");
        }
        if (scanner.isOfflineMode()) {
            args.add("--offline");
            args.add("true");
        }
        
        // 추가 인자 (Raw String)
        String additionalArgs = Util.fixEmptyAndTrim(scanner.getAdditionalArguments());
        if (additionalArgs != null) {
            args.addTokenized(env.expand(additionalArgs));
        }

        // 4. 로그 출력 및 실행
        listener.getLogger().println("[BlackDuck C/C++] Executing command:");
        // listener.getLogger().println(args.toStringWithQuote());

        int exitCode = launcher.launch()
            .cmds(args)
            .envs(env)
            .stdout(listener)
            .pwd(workspace)
            .join();

        if (exitCode != 0) {
            throw new AbortException("Black Duck C/C++ scan failed with exit code: " + exitCode);
        }
    }

    // 헬퍼 메소드: 값이 있을 때만 인자를 추가
    private void addArg(ArgumentListBuilder args, String flag, String value, EnvVars env) {
        String resolved = Util.fixEmptyAndTrim(value);
        if (resolved != null) {
            args.add(flag);
            args.add(env.expand(resolved));
        }
    }
}