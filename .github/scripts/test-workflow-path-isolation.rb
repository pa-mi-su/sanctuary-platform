#!/usr/bin/env ruby
# Verify that content-admin changes cannot select native workflows.
require 'yaml'
require 'minitest/autorun'
require 'json'
require 'open3'

class WorkflowPathIsolationTest < Minitest::Test
  def workflow(name)
    YAML.load_file(File.join(__dir__, '..', 'workflows', name))
  end

  def triggers?(name, event, file)
    config = workflow(name)
    paths = (config['on'] || config[true]).fetch(event).fetch('paths')
    selected = false
    paths.each do |pattern|
      excluded = pattern.start_with?('!')
      pattern = pattern.delete_prefix('!')
      pattern += '/*' if pattern.end_with?('/**')
      selected = !excluded if File.fnmatch?(pattern, file, File::FNM_PATHNAME | File::FNM_DOTMATCH)
    end
    selected
  end

  def test_admin_changes_do_not_trigger_native_builds
    files = %w[apps/web/src/app/admin/admin-page.component.ts apps/api/src/main/java/app/sanctuary/api/admin/AdminController.java apps/api/src/main/resources/db/migration/V20__content_admin.sql package-lock.json .github/workflows/web-prod-deploy.yml .github/workflows/api-prod-deploy.yml]
    %w[ios-pipeline.yml android-pipeline.yml].each do |name|
      %w[push pull_request].each do |event|
        files.each { |file| refute triggers?(name, event, file), "#{name}: #{file} must not select #{event}" }
      end
    end
  end

  def test_native_source_still_selects_its_own_build
    %w[push pull_request].each do |event|
      assert triggers?('ios-pipeline.yml', event, 'apps/ios/Sanctuary/ContentView.swift')
      assert triggers?('android-pipeline.yml', event, 'apps/android/app/src/main/Test.kt')
      refute triggers?('ios-pipeline.yml', event, 'apps/ios/README.md')
      refute triggers?('android-pipeline.yml', event, 'apps/android/README.md')
    end
  end

  def test_admin_selects_web_and_api_validation
    assert triggers?('web-prod-deploy.yml', 'pull_request', 'apps/web/src/app/admin/admin-page.component.ts')
    assert triggers?('api-prod-deploy.yml', 'pull_request', 'apps/api/src/main/java/app/sanctuary/api/admin/AdminController.java')
  end
  def test_ecs_rendering_keeps_admin_secret_out_of_plain_environment
    %w[api-prod-deploy.yml api-dev-deploy.yml].each do |name|
      run = workflow(name).fetch('jobs').fetch('deploy').fetch('steps').map { |step| step['run'] }.compact.find { |script| script.include?("'del(") }
      program = run.match(/'(del\([\s\S]+?)' task-definition.json/)[1]
      %w[true false].each do |enabled|
        args = run.scan(/--arg (\w+) /).flatten.flat_map { |key| ['--arg', key, key == 'admin_enabled' ? enabled : "fixture-#{key}"] }
        input = { 'taskDefinitionArn' => 'old', 'containerDefinitions' => [{ 'name' => 'Main', 'environment' => [], 'secrets' => [] }] }
        output, error, status = Open3.capture3('jq', *args, program, stdin_data: JSON.generate(input))
        assert status.success?, error
        rendered = JSON.parse(output)
        assert_equal 'fixture-execution_role', rendered['executionRoleArn']
        assert_equal 'fixture-task_role', rendered['taskRoleArn']
        container = rendered.fetch('containerDefinitions').first
        environment = container.fetch('environment').to_h { |entry| [entry['name'], entry['value']] }
        assert_equal enabled, environment['SANCTUARY_ADMIN_ENABLED']
        assert_equal 'fixture-admin_sub', environment['SANCTUARY_ADMIN_OWNER_SUB']
        refute environment.key?('SANCTUARY_ADMIN_ENCRYPTION_KEY')
        secret = container.fetch('secrets').find { |entry| entry['name'] == 'SANCTUARY_ADMIN_ENCRYPTION_KEY' }
        enabled == 'true' ? assert_equal('fixture-admin_key_secret', secret['valueFrom']) : assert_nil(secret)
      end
    end
  end

  def test_push_credential_is_injected_only_when_enabled
    %w[api-dev-deploy.yml api-prod-deploy.yml].each do |name|
      run = workflow(name).fetch('jobs').fetch('deploy').fetch('steps').find { |step| step.fetch('run', '').include?('--arg admin_key_secret') }.fetch('run')
      program = run.match(/'del\((.*?)\)' task-definition.json/m)[0].sub(/' task-definition.json\z/, '').delete_prefix("'")
      %w[true false].each do |enabled|
        args = run.scan(/--arg (\w+) /).flatten.flat_map { |key| ['--arg', key, key == 'push_enabled' ? enabled : 'fixture-' + key] }
        input = { 'containerDefinitions' => [{ 'name' => 'Main', 'environment' => [], 'secrets' => [] }] }
        output, error, status = Open3.capture3('jq', *args, program, stdin_data: JSON.generate(input))
        assert status.success?, error
        container = JSON.parse(output).fetch('containerDefinitions').first
        env = container.fetch('environment').to_h { |entry| [entry['name'], entry['value']] }
        assert_equal enabled, env['SANCTUARY_PUSH_ENABLED']
        refute env.key?('SANCTUARY_FIREBASE_SERVICE_ACCOUNT_JSON')
        secret = container.fetch('secrets').find { |entry| entry['name'] == 'SANCTUARY_FIREBASE_SERVICE_ACCOUNT_JSON' }
        enabled == 'true' ? assert_equal('fixture-firebase_secret', secret['valueFrom']) : assert_nil(secret)
      end
    end
  end

  def test_api_tests_never_inherit_live_push_enablement
    %w[api-dev-deploy.yml api-prod-deploy.yml].each do |name|
      workflow(name).fetch('jobs').each_value do |job|
        job.fetch('steps').select { |step| step['name'] == 'Run API tests' }.each do |step|
          assert_equal 'false', step.fetch('env').fetch('SANCTUARY_PUSH_ENABLED'), name
        end
      end
    end
  end

  def test_ios_archives_do_not_force_app_profiles_onto_packages
    source = File.read(File.join(__dir__, '..', 'workflows', 'ios-pipeline.yml'))
    archives = source.split('          xcodebuild ').drop(1).select { |command| command.include?("\n            archive\n") }.map { |command| command.split("\n            archive").first }
    assert_equal 3, archives.size
    archives.each do |command|
      refute_match(/PROVISIONING_PROFILE_SPECIFIER=|CODE_SIGN_STYLE=|CODE_SIGN_IDENTITY=|DEVELOPMENT_TEAM=/, command)
    end
    project = File.read(File.join(__dir__, '..', '..', 'apps', 'ios', 'Sanctuary.xcodeproj', 'project.pbxproj'))
    %w[Dev UAT Prod].each { |stage| assert_includes project, 'PROVISIONING_PROFILE_SPECIFIER = "Sanctuary ' + stage + ' App Store";' }
  end

  def test_delayed_pr_checks_cannot_cancel_deployments
    %w[api-dev-deploy.yml api-prod-deploy.yml web-dev-deploy.yml web-prod-deploy.yml].each do |name|
      group = workflow(name).fetch('concurrency').fetch('group')
      # A merged PR may report refs/heads/main; its number must still distinguish it.
      assert_includes group, 'github.event.pull_request.number || github.ref', name
    end
  end

  def test_web_entry_page_publishes_after_assets_without_deleting_old_bundles
    %w[web-dev-deploy.yml web-prod-deploy.yml].each do |name|
      steps = workflow(name).fetch('jobs').fetch('deploy').fetch('steps')
      sync = steps.find { |step| step['name'] == 'Sync web build to S3' }.fetch('run')
      refute_includes sync, '--delete'
      assert_includes sync, '--exclude "index.html"'
      names = steps.map { |step| step['name'] }
      assert_operator names.index('Publish entry page after assets'), :>, names.index('Publish admin entry as HTML')
      assert_operator names.index('Publish entry page after assets'), :<, names.index('Invalidate CloudFront cache')
    end
  end

  def test_ios_caches_separate_sdk_configuration_and_preserve_runners
    jobs = workflow('ios-pipeline.yml').fetch('jobs')
    jobs.each do |name, job|
      assert_equal(name == 'validate' ? 'macos-15' : 'macos-15-intel', job.fetch('runs-on'))
      steps = job.fetch('steps')
      packages = steps.find { |step| step['name'] == 'Cache Swift packages' }.fetch('with')
      assert_includes packages.fetch('key'), 'runner.arch'
      assert_includes packages.fetch('key'), 'steps.xcode.outputs.cache-key'
      assert_includes packages.fetch('key'), 'Package.resolved'
      compilation = steps.find { |step| ['Cache simulator compilation', 'Cache device compilation'].include?(step['name']) }.fetch('with')
      assert_includes compilation.fetch('key'), 'github.sha'
      assert_includes compilation.fetch('key'), 'steps.xcode.outputs.cache-key'
      assert_includes compilation.fetch('key'), name == 'validate' ? 'steps.resolve.outputs.scheme' : 'github.job'
      refute_match(/keychain|private_keys|p12|mobileprovision|AuthKey/i, compilation.fetch('path'))
    end
  end

  def test_ios_ui_gate_builds_once_and_keeps_all_journeys
    job = workflow('ios-pipeline.yml').fetch('jobs').fetch('validate')
    assert_equal 35, job.fetch('timeout-minutes')
    steps = job.fetch('steps')
    cache = steps.find { |step| step['name'] == 'Cache simulator compilation' }.fetch('with')
    assert_includes cache.fetch('path'), 'SanctuaryGestureDerivedData'
    scripts = steps.map { |step| step.fetch('run', '') }.join("\n")
    assert_equal 1, scripts.scan('build-for-testing').size
    assert_equal 1, scripts.scan('test-without-building').size
    assert_includes scripts, 'apps/ios/Scripts/GestureUITests.swift apps/ios/Scripts/LearningUITests.swift'
    assert_includes scripts, 'simctl bootstatus'
    assert_includes scripts, '--runtime-version 18.6'
    assert_includes scripts, '-test-timeouts-enabled YES'
    refute_includes scripts, 'for attempt in 1 2 3'
    refute_includes scripts, '-only-testing:'
    refute_includes scripts, '-skip-testing:'
    %w[.github/scripts/ios-run-phase.sh .github/scripts/ios-select-simulator.py .github/scripts/test-ios-pipeline.py].each do |path|
      assert triggers?('ios-pipeline.yml', 'pull_request', path)
      refute triggers?('ios-pipeline.yml', 'push', path)
    end
  end

  def test_only_simulator_validation_restricts_the_architecture
    source = File.read(File.join(__dir__, '..', 'workflows', 'ios-pipeline.yml'))
    assert_equal 1, source.scan('ARCHS="$(uname -m)" ONLY_ACTIVE_ARCH=YES').size
    jobs = workflow('ios-pipeline.yml').fetch('jobs')
    run = jobs.fetch('validate').fetch('steps').find { |step| step['name'] == 'Build iOS app for simulator' }.fetch('run')
    assert_includes run, 'SanctuaryGestureDerivedData'
    assert_includes run, 'SanctuarySourcePackages'
    assert_includes run, '-showBuildTimingSummary'
    jobs.reject { |name, _| name == 'validate' }.each_value do |job|
      archive = job.fetch('steps').find { |step| step.fetch('run', '').include?('-archivePath') }.fetch('run')
      assert_includes archive, 'SanctuaryDeviceDerivedData'
      assert_includes archive, 'SanctuarySourcePackages'
      refute_includes archive, 'ONLY_ACTIVE_ARCH'
    end
  end

  def test_ios_workflow_changes_validate_without_triggering_push_uploads
    assert triggers?('ios-pipeline.yml', 'pull_request', '.github/workflows/ios-pipeline.yml')
    refute triggers?('ios-pipeline.yml', 'push', '.github/workflows/ios-pipeline.yml')
    detect = workflow('ios-pipeline.yml').fetch('jobs').fetch('validate').fetch('steps').find { |step| step['id'] == 'changes' }.fetch('run')
    assert_includes detect, 'git diff --quiet FETCH_HEAD...HEAD -- apps/ios contracts/learning .github/workflows/ios-pipeline.yml'
  end

  def test_learning_contract_changes_validate_without_push_deployments
    %w[ios-pipeline.yml android-pipeline.yml api-dev-deploy.yml api-prod-deploy.yml].each do |name|
      assert triggers?(name, 'pull_request', 'contracts/learning/v1/examples.json')
      refute triggers?(name, 'push', 'contracts/learning/v1/examples.json')
    end
  end
  def test_learning_recovery_and_curriculum_changes_select_validation_only
    assert triggers?('ios-pipeline.yml', 'pull_request', 'scripts/verify-ios-learning-recovery.sh')
    refute triggers?('ios-pipeline.yml', 'push', 'scripts/verify-ios-learning-recovery.sh')
    %w[api-dev-deploy.yml api-prod-deploy.yml].each do |name|
      assert triggers?(name, 'pull_request', 'content/learning/initial-curriculum.en.json')
      refute triggers?(name, 'push', 'content/learning/initial-curriculum.en.json')
    end
  end

end
