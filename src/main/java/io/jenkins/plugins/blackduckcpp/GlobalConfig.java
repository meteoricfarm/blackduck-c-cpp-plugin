package io.jenkins.plugins.blackduckcpp;

import java.io.File;
import java.net.MalformedURLException;
import java.net.URL;

import hudson.Extension;
import hudson.util.FormValidation;
import jenkins.model.GlobalConfiguration;
import net.sf.json.JSONObject;
import org.kohsuke.stapler.QueryParameter;
import org.kohsuke.stapler.StaplerRequest;

/**
 * Jenkins의 '시스템 설정' 페이지에서 Black Duck C/C++ 플러그인의 전역 설정을 담당하는 클래스입니다.
 */
@Extension // 이 클래스가 Jenkins의 확장 기능임을 등록합니다.
public class GlobalConfig extends GlobalConfiguration {

    // 설정 값들을 저장할 필드
    private String blackduckUrl;
    private String executablePath;

    /**
     * 이 클래스의 인스턴스를 가져오는 정적 메소드.
     * 다른 코드에서 전역 설정 값을 읽을 때 사용합니다.
     * 예: GlobalConfig.get().getBlackduckUrl()
     */
    public static GlobalConfig get() {
        return GlobalConfiguration.all().get(GlobalConfig.class);
    }

    /**
     * 생성자.
     * Jenkins가 시작될 때 디스크에 저장된 설정(config.xml)을 불러옵니다.
     */
    public GlobalConfig() {
        load();
    }

    // 각 필드에 대한 getter 메소드. Jelly 파일에서 값을 표시할 때 사용됩니다.
    public String getBlackduckUrl() {
        return blackduckUrl;
    }

    public String getExecutablePath() {
        return executablePath;
    }

    // 각 필드에 대한 setter 메소드. Jelly 파일에서 값을 저장할 때 필요합니다.
    public void setBlackduckUrl(String blackduckUrl) {
        this.blackduckUrl = blackduckUrl;
    }

    public void setExecutablePath(String executablePath) {
        this.executablePath = executablePath;
    }


    /**
     * 관리자가 '시스템 설정' 페이지에서 '저장' 버튼을 누를 때 호출됩니다.
     *
     * @param req      Stapler 요청 객체
     * @param formData UI에서 전송된 JSON 형식의 데이터
     * @return 성공 시 true
     * @throws FormException 예외 발생 시
     */
    @Override
    public boolean configure(StaplerRequest req, JSONObject formData) throws FormException {
        // formData를 현재 객체의 필드에 자동으로 바인딩(매핑)합니다.
        req.bindJSON(this, formData);
        // 변경된 설정 값을 디스크에 저장합니다.
        save();
        return true;
    }

    /**
     * '시스템 설정' 페이지에 표시될 섹션의 제목입니다.
     * @return 섹션 제목
     */
    @Override
    public String getDisplayName() {
        // TODO: 나중에 Messages.properties로 옮기는 것이 좋습니다.
        return "Black Duck C/C++";
    }

    // =================================================
    // 입력값 검증 (Validation) 메소드들
    // =================================================

    /**
     * 'blackduckUrl' 필드의 유효성을 검사합니다.
     * @param value 사용자가 입력한 URL 값
     * @return FormValidation 객체 (ok, warning, error)
     */
    public FormValidation doCheckBlackduckUrl(@QueryParameter String value) {
        if (value == null || value.isEmpty()) {
            return FormValidation.error("Black Duck 서버 URL을 입력해주세요.");
        }
        try {
            new URL(value);
        } catch (MalformedURLException e) {
            return FormValidation.error("유효한 URL 형식이 아닙니다. (예: http://blackduck.example.com)");
        }
        return FormValidation.ok();
    }

    /**
     * 'executablePath' 필드의 유효성을 검사합니다.
     * @param value 사용자가 입력한 파일 경로 값
     * @return FormValidation 객체 (ok, warning, error)
     */
    public FormValidation doCheckExecutablePath(@QueryParameter String value) {
        // Jenkins 컨트롤러에서 경로를 확인합니다. 에이전트에서의 경로는 빌드 시에 확인해야 합니다.
        File file = new File(value);
        if (!file.isAbsolute()) {
            return FormValidation.warning("절대 경로를 사용하는 것을 권장합니다.");
        }
        // 실제 파일 존재 여부나 실행 가능 여부는 에이전트마다 다를 수 있으므로,
        // 여기서는 간단한 경고 메시지만 표시하거나 기본적인 형식만 검사할 수 있습니다.
        return FormValidation.ok();
    }
}
