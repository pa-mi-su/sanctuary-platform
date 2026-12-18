#!/usr/bin/env ruby
require 'minitest/autorun'
require 'json'
require 'tempfile'
require 'open3'
require 'yaml'
require 'tmpdir'

class ProductionPushTest < Minitest::Test
  SECRET = 'arn:aws:secretsmanager:us-east-1:123456789012:secret:synthetic-firebase'
  def resolve(current: 'true', secret: SECRET, override: '', secret_override: '', containers: nil)
    main = { name: 'Main', environment: [{ name: 'SANCTUARY_PUSH_ENABLED', value: current }],
             secrets: secret ? [{ name: 'SANCTUARY_FIREBASE_SERVICE_ACCOUNT_JSON', valueFrom: secret }] : [] }
    Tempfile.create(['production-task', '.json']) do |f|
      f.write(JSON.generate({ containerDefinitions: containers || [main] })); f.flush
      Open3.capture3({ 'SANCTUARY_PUSH_ENABLED' => override, 'FIREBASE_SECRET_ARN' => secret_override },
        'bash', '-euo', 'pipefail', '-c',
        'source "$1" "$2"; printf "%s\\n%s\\n" "$SANCTUARY_PUSH_ENABLED" "$FIREBASE_SECRET_ARN"',
        'test', File.join(__dir__, 'resolve-production-push.sh'), f.path)
    end
  end
  def test_missing_variables_preserve_working_production
    out, err, status = resolve
    assert status.success?, err
    assert_equal "true\n#{SECRET}\n", out
  end
  def test_disabled_production_remains_disabled
    out, err, status = resolve(current: 'false', secret: nil)
    assert status.success?, err
    assert_equal "false\n\n", out
  end
  def test_explicit_overrides_are_respected
    replacement = SECRET + '-replacement'
    out, err, status = resolve(current: 'false', override: 'true', secret_override: replacement)
    assert status.success?, err
    assert_equal "true\n#{replacement}\n", out
    out, err, status = resolve(override: 'false')
    assert status.success?, err
    assert_equal "false\n#{SECRET}\n", out
  end
  def test_enabled_without_credentials_stops_deployment
    _, _, status = resolve(secret: nil)
    refute status.success?
  end
  def test_invalid_override_stops_deployment
    _, _, status = resolve(override: 'typo')
    refute status.success?
  end
  def test_missing_main_container_stops_deployment
    _, _, status = resolve(containers: [])
    refute status.success?
  end
  def test_workflow_uses_resolver_before_registering
    workflow = YAML.load_file(File.join(__dir__, '..', 'workflows', 'api-prod-deploy.yml'))
    jobs = workflow.fetch('jobs')
    assert_equal '${{ vars.API_PROD_FIREBASE_NOTIFICATIONS_ENABLED }}', jobs.fetch('deploy').fetch('env').fetch('SANCTUARY_PUSH_ENABLED')
    run = jobs.fetch('deploy').fetch('steps').find { |s| s['name'] == 'Register ECS production task definition revision' }.fetch('run')
    assert_operator run.index('source .github/scripts/resolve-production-push.sh task-definition.json'), :<, run.index('aws ecs register-task-definition')
    %w[build deploy].each do |job|
      assert jobs.fetch(job).fetch('steps').any? { |s| s['run'] == 'ruby .github/scripts/test-production-push.rb' }
    end
  end
  def test_real_task_renderer_keeps_firebase_enabled_and_attached
    workflow = YAML.load_file(File.join(__dir__, '..', 'workflows', 'api-prod-deploy.yml'))
    step = workflow.fetch('jobs').fetch('deploy').fetch('steps').find { |s| s['name'] == 'Register ECS production task definition revision' }.fetch('run')
    renderer = step[step.index("jq \\\n")...step.index('new_task_definition=')]
    settings = renderer.scan(/\$\{(\w+)\}/).flatten.uniq.to_h { |key| [key, ''] }
    settings.merge!('SANCTUARY_PUSH_ENABLED' => '', 'FIREBASE_SECRET_ARN' => '', 'EXPECTED_API_IMAGE' => 'candidate:sha')
    Dir.mktmpdir('production-push-render') do |dir|
      File.write(File.join(dir, 'task-definition.json'), JSON.generate({ containerDefinitions: [
        { name: 'Main', image: 'current:sha', environment: [{ name: 'SANCTUARY_PUSH_ENABLED', value: 'true' }],
          secrets: [{ name: 'SANCTUARY_FIREBASE_SERVICE_ACCOUNT_JSON', valueFrom: SECRET }] }
      ] }))
      resolver = File.join(__dir__, 'resolve-production-push.sh')
      _, err, status = Open3.capture3(settings, 'bash', '-euo', 'pipefail', '-c',
        'source "$1" task-definition.json' + "\n" + renderer, 'test', resolver, chdir: dir)
      assert status.success?, err
      main = JSON.parse(File.read(File.join(dir, 'new-task-definition.json'))).fetch('containerDefinitions').first
      assert_includes main.fetch('environment'), { 'name' => 'SANCTUARY_PUSH_ENABLED', 'value' => 'true' }
      assert_includes main.fetch('secrets'), { 'name' => 'SANCTUARY_FIREBASE_SERVICE_ACCOUNT_JSON', 'valueFrom' => SECRET }
      assert_equal 'candidate:sha', main.fetch('image')
    end
  end
end
