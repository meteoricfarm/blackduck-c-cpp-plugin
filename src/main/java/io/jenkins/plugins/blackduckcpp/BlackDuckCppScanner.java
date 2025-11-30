package io.jenkins.plugins.blackduckcpp;

import com.cloudbees.plugins.credentials.CredentialsMatchers;
import com.cloudbees.plugins.credentials.CredentialsProvider;
import com.cloudbees.plugins.credentials.common.StandardListBoxModel;
import com.cloudbees.plugins.credentials.domains.DomainRequirement;
import hudson.AbortException;
import hudson.EnvVars;
import hudson.Extension;
import hudson.FilePath;
import hudson.Launcher;
import hudson.Util;
import hudson.model.AbstractBuild;
import hudson.model.AbstractProject;
import hudson.model.Item;
import hudson.model.Queue;
import hudson.model.Run;
import hudson.model.TaskListener;
import hudson.model.queue.Tasks;
import hudson.security.ACL;
import hudson.tasks.BuildStepDescriptor;
import hudson.tasks.BuildStepMonitor;
import hudson.tasks.Builder;
import hudson.util.ArgumentListBuilder;
import hudson.util.FormValidation;
import hudson.util.ListBoxModel;
import java.io.IOException;
import java.io.Serializable;
import java.util.Collections;
import edu.umd.cs.findbugs.annotations.NonNull;
import jenkins.model.Jenkins;
import jenkins.tasks.SimpleBuildStep;
import org.jenkinsci.Symbol;
import org.jenkinsci.plugins.plaincredentials.StringCredentials;
import org.kohsuke.stapler.AncestorInPath;
import org.kohsuke.stapler.DataBoundConstructor;
import org.kohsuke.stapler.DataBoundSetter;
import org.kohsuke.stapler.QueryParameter;

/**
 * Jenkins 빌드 스텝으로 제공될 Black Duck C/C++ 스캐너입니다.
 *
 * <p>config.jelly에 정의된 입력 요소와 {@link DataBoundConstructor}, {@link DataBoundSetter}
 * 를 연결하여 작업 구성에서 전달된 값을 런타임에 활용할 수 있도록 합니다.</p>
 */
public class BlackDuckCppScanner extends Builder implements SimpleBuildStep, Serializable {

    private static final long serialVersionUID = 1L;

    private final String projectName;
    private final String projectVersion;
    private final String credentialsId;
    private final String buildDirectory;

    private String buildCommand;
    private String codeLocationName;
    private String configFilePath;
    private String outputDirectory;
    private String additionalArguments;
    private boolean skipBuild;
    private boolean verbose;
    private boolean insecureSsl;
    private boolean offlineMode;

    @DataBoundConstructor
    public BlackDuckCppScanner(
        String projectName,
        String projectVersion,
        String credentialsId,
        String buildDirectory
    ) {
        this.projectName = Util.fixEmptyAndTrim(projectName);
        this.projectVersion = Util.fixEmptyAndTrim(projectVersion);
        this.credentialsId = Util.fixEmptyAndTrim(credentialsId);
        this.buildDirectory = Util.fixEmptyAndTrim(buildDirectory);
    }
    
    public String getProjectName() {
        return projectName;
    }
    public String getProjectVersion() {
        return projectVersion;
    }
    public String getCredentialsId() {
        return credentialsId;
    }
    public String getBuildDirectory() {
        return buildDirectory;
    }

    public String getBuildCommand() {
        return buildCommand;
    }

    @DataBoundSetter
    public void setBuildCommand(String buildCommand) {
        this.buildCommand = Util.fixEmptyAndTrim(buildCommand);
    }

    public String getCodeLocationName() {
        return codeLocationName;
    }

    @DataBoundSetter
    public void setCodeLocationName(String codeLocationName) {
        this.codeLocationName = Util.fixEmptyAndTrim(codeLocationName);
    }

    public String getConfigFilePath() {
        return configFilePath;
    }

    @DataBoundSetter
    public void setConfigFilePath(String configFilePath) {
        this.configFilePath = Util.fixEmptyAndTrim(configFilePath);
    }

    public String getOutputDirectory() {
        return outputDirectory;
    }

    @DataBoundSetter
    public void setOutputDirectory(String outputDirectory) {
        this.outputDirectory = Util.fixEmptyAndTrim(outputDirectory);
    }

    public String getAdditionalArguments() {
        return additionalArguments;
    }

    @DataBoundSetter
    public void setAdditionalArguments(String additionalArguments) {
        this.additionalArguments = Util.fixEmptyAndTrim(additionalArguments);
    }

    public boolean isSkipBuild() {
        return skipBuild;
    }

    @DataBoundSetter
    public void setSkipBuild(boolean skipBuild) {
        this.skipBuild = skipBuild;
    }

    public boolean isVerbose() {
        return verbose;
    }

    @DataBoundSetter
    public void setVerbose(boolean verbose) {
        this.verbose = verbose;
    }

    public boolean isInsecureSsl() {
        return insecureSsl;
    }

    @DataBoundSetter
    public void setInsecureSsl(boolean insecureSsl) {
        this.insecureSsl = insecureSsl;
    }

    public boolean isOfflineMode() {
        return offlineMode;
    }

    @DataBoundSetter
    public void setOfflineMode(boolean offlineMode) {
        this.offlineMode = offlineMode;
    }

    @Override
    public void perform(
        @NonNull Run<?, ?> run,
        @NonNull FilePath workspace,
        @NonNull Launcher launcher,
        @NonNull TaskListener listener
    ) throws InterruptedException, IOException {
        
        // 1. 전역 설정 가져오기
        GlobalConfig globalConfig = GlobalConfig.get();
        if (globalConfig == null) {
            throw new AbortException("Global configuration for Black Duck C/C++ plugin is unavailable.");
        }

        // 2. 실행 전담 객체(Runner) 생성 및 실행 위임
        // 'this'를 넘겨줌으로써 Scanner가 가진 모든 설정값을 Runner가 사용할 수 있게 함
        BlackDuckCppRunner runner = new BlackDuckCppRunner(this, globalConfig);
        runner.run(run, workspace, launcher, listener);
    }

    @Override
    public BuildStepMonitor getRequiredMonitorService() {
        return BuildStepMonitor.NONE;
    }

    private EnvVars buildEnvironment(Run<?, ?> run, TaskListener listener) throws IOException, InterruptedException {
        EnvVars env = run.getEnvironment(listener);
        if (run instanceof AbstractBuild<?, ?>) {
            env.putAll(((AbstractBuild<?, ?>) run).getBuildVariables());
        }
        return env;
    }

    private String requireAndExpand(EnvVars env, String rawValue, String fieldLabel) throws AbortException {
        String trimmed = Util.fixEmptyAndTrim(rawValue);
        if (trimmed == null) {
            throw new AbortException(fieldLabel + " is required.");
        }
        String expanded = Util.fixEmptyAndTrim(env.expand(trimmed));
        if (expanded == null) {
            throw new AbortException(fieldLabel + " resolved to an empty value.");
        }
        return expanded;
    }

    private String expandOptional(EnvVars env, String rawValue) {
        String trimmed = Util.fixEmptyAndTrim(rawValue);
        if (trimmed == null) {
            return null;
        }
        return Util.fixEmptyAndTrim(env.expand(trimmed));
    }

    public String resolveApiToken(Run<?, ?> run) throws AbortException {
        if (Util.fixEmptyAndTrim(credentialsId) == null) {
            throw new AbortException("Black Duck API Token credential을 선택하세요.");
        }
        StringCredentials credentials = CredentialsProvider.findCredentialById(
            credentialsId,
            StringCredentials.class,
            run,
            Collections.emptyList()
        );
        if (credentials == null) {
            throw new AbortException("선택한 Credential을 찾을 수 없습니다: " + credentialsId);
        }
        return credentials.getSecret().getPlainText();
    }

    @Symbol("blackduckCppScanner")
    @Extension
    public static class DescriptorImpl extends BuildStepDescriptor<Builder> {

        @Override
        public boolean isApplicable(Class<? extends AbstractProject> jobType) {
            return true;
        }

        @Override
        public String getDisplayName() {
            return "Black Duck C/C++ Scan";
        }

        public FormValidation doCheckProjectName(@QueryParameter String value) {
            if (Util.fixEmptyAndTrim(value) == null) {
                return FormValidation.error("프로젝트 이름을 입력하세요.");
            }
            return FormValidation.ok();
        }

        public FormValidation doCheckProjectVersion(@QueryParameter String value) {
            if (Util.fixEmptyAndTrim(value) == null) {
                return FormValidation.error("프로젝트 버전을 입력하세요.");
            }
            return FormValidation.ok();
        }

        public FormValidation doCheckBuildDirectory(@QueryParameter String value) {
            if (Util.fixEmptyAndTrim(value) == null) {
                return FormValidation.error("빌드 디렉터리를 입력하세요.");
            }
            return FormValidation.ok();
        }

        public FormValidation doCheckCredentialsId(@QueryParameter String value) {
            if (Util.fixEmptyAndTrim(value) == null) {
                return FormValidation.error("Black Duck API Token Credential을 선택하세요.");
            }
            return FormValidation.ok();
        }

        public ListBoxModel doFillCredentialsIdItems(@AncestorInPath Item context) {
            // [수정 1] 체이닝을 풀어서 타입 변환 에러 방지
            StandardListBoxModel model = new StandardListBoxModel();
            model.includeEmptyValue();

            // 권한 확인
            if ((context == null && !Jenkins.get().hasPermission(Jenkins.ADMINISTER))
                || (context != null && !context.hasPermission(Item.CONFIGURE))) {
                return model;
            }

            // [수정 2] 삼항 연산자 대신 if-else로 분리하여 명확한 메서드 호출 유도
            if (context == null) {
                // context가 null이면 Jenkins(ItemGroup) 레벨에서 조회
                return model.includeMatchingAs(
                    ACL.SYSTEM,
                    Jenkins.get(),
                    StringCredentials.class,
                    Collections.emptyList(),
                    CredentialsMatchers.always()
                );
            } else {
                // context가 있으면 Item 레벨에서 조회
                return model.includeMatchingAs(
                    context instanceof Queue.Task ? Tasks.getAuthenticationOf((Queue.Task) context) : ACL.SYSTEM,
                    context,
                    StringCredentials.class,
                    Collections.emptyList(),
                    CredentialsMatchers.always()
                );
            }
        }
    }
}
